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

package com.davils.kapi.mcp.server.fixture

import io.ktor.client.request.HttpRequestBuilder
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.milliseconds

private const val RESULT: String = "result"

private const val STATUS: String = "status"

private const val TASKS: String = """"extensions":{"io.modelcontextprotocol/tasks":{}}"""

internal class TaskClient(
    private val client: Visitor,
    private val own: JsonObject = holding,
    private val block: HttpRequestBuilder.() -> Unit = {},
) {
    suspend fun ask(method: String, params: String): JsonObject =
        answerOf(client.ask(stateless(method = method, params = params, own = own), block))

    suspend fun call(name: String): JsonObject =
        ask(method = "tools/call", params = """{"name":"$name","arguments":{}}""").member(RESULT)

    suspend fun begin(name: String): String = call(name).text("taskId")

    suspend fun about(id: String, method: String = "tasks/get", more: String = ""): JsonObject =
        ask(method = method, params = """{"taskId":"$id"$more}""")

    suspend fun answer(id: String, answers: String): JsonObject =
        about(id = id, method = "tasks/update", more = ""","inputResponses":$answers""")

    suspend fun statusOf(id: String): String {
        val task = about(id).member(RESULT)
        return task.text(STATUS)
    }

    suspend fun awaited(id: String, status: String): JsonObject {
        var task = about(id).member(RESULT)
        while (task.text(STATUS) != status) {
            delay(5.milliseconds)
            task = about(id).member(RESULT)
        }
        return task
    }

    companion object {
        val holding: JsonObject = capable(""""elicitation":{},$TASKS""")

        val visiting: JsonObject = capable(""""elicitation":{"url":{}},$TASKS""")

        val silent: JsonObject = capable(TASKS)

        private fun capable(capabilities: String): JsonObject =
            objectOf("""{"io.modelcontextprotocol/clientCapabilities":{$capabilities}}""")
    }
}
