/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.connection
import com.davils.kapi.mcp.client.question.AnswerSettingsBuilder
import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kapi.runtime.core.destination.destinationPolicy
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrNull
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val ROUNDS: Int = 2

private val nothing: JsonObject = JsonObject(emptyMap())

internal val local: DestinationPolicy = destinationPolicy {
    schemes = setOf("http")
    hosts = setOf("127.0.0.1", "localhost")
}

private val agreeing: QuestionHandler = QuestionHandler { question ->
    when (val request = question.request) {
        is InputRequest.Form -> InputAnswer.Accepted(request.defaults)
        is InputRequest.Link -> InputAnswer.Accepted()
    }
}

internal object ConformanceClient {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val assignment = Assignment.of(arguments.last())
        val failures = runBlocking {
            HttpClient(CIO) { followRedirects = false }.use { http -> visited(http, assignment) }
        }
        check(failures.isEmpty()) { "${assignment.scenario}: $failures" }
    }

    private suspend fun visited(http: HttpClient, assignment: Assignment): List<Outcome<*, *>> {
        val server = remoteServer("suite") { endpoint = RemoteEndpoint.Http(assignment.address) }
        val visitor = Visitor(http, assignment)
        val known = visitor.known()
        val proofs = visitor.proofs()
        val connection = connection(http, server) {
            mode = assignment.mode
            destinations = local
            answers(::agree)
            if (assignment.scenario.startsWith("auth/")) {
                login {
                    destinations = local
                    visitor.prepare(this, known, proofs)
                }
            }
        }
        val outcomes = worked(connection, assignment)
        connection.close()
        return outcomes.filterNot { outcome -> outcome is Outcome.Success }
    }

    private fun agree(settings: AnswerSettingsBuilder) {
        settings.forms = agreeing
    }

    private suspend fun worked(connection: Connection, assignment: Assignment): List<Outcome<*, *>> {
        val listed = connection.tools()
        val tools = listed.getOrNull().orEmpty()
        val rounds = ROUNDS.takeIf { assignment.scenario == "auth/authorization-server-migration" } ?: 1
        if (assignment.scenario == "http-standard-headers") visitOthers(connection)
        return listOf(listed) + (1..rounds).flatMap { called(connection, tools, assignment) }
    }

    private suspend fun visitOthers(connection: Connection) {
        val _ = connection.resources()
        val _ = connection.prompts()
        val _ = connection.read("file:///path/to/file%20name.txt")
        val _ = connection.render("test_prompt")
    }

    private suspend fun called(
        connection: Connection,
        tools: List<Tool>,
        assignment: Assignment,
    ): List<Outcome<*, *>> {
        val given = assignment.calls.map { call ->
            call.getValue("name").jsonPrimitive.content to call.getValue("arguments").jsonObject
        }
        val calls = given.ifEmpty { tools.map { tool -> tool.definition.name to argumentsOf(tool, tools) } }
        return calls.map { [name, arguments] -> connection.call(name, arguments) }
    }

    private fun argumentsOf(tool: Tool, tools: List<Tool>): JsonObject {
        val properties = tool.definition.input["properties"] as? JsonObject ?: nothing
        val another = tools.firstOrNull { other -> other != tool }?.takeIf { "schema" in properties }
        if (another != null) return JsonObject(mapOf("schema" to another.definition.input))
        return JsonObject(properties.mapValues { [_, schema] -> Samples.of(schema.jsonObject) })
    }
}
