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

package com.davils.kapi.mcp.operation.fixture

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.approval.ApprovalPolicy
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.operation.OperationCaller
import com.davils.kapi.mcp.operation.OperationsBuilder
import com.davils.kapi.mcp.operation.operations
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kore.core.outcome.Outcome
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

const val JSON_TYPE: String = "application/json"

fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

fun answer(status: Int, content: String = "", type: String? = JSON_TYPE, location: String? = null): Exchange {
    val fields = listOfNotNull(
        type?.let { found -> "Content-Type" to listOf(found) },
        location?.let { found -> "Location" to listOf(found) },
    )
    return Exchange.Answered(status, headersOf(fields.toMap()), content.encodeToByteString())
}

class Api(configure: OperationsBuilder.() -> Unit = {}, private val answer: suspend (Call) -> Exchange) {
    private val seen: MutableList<Call> = mutableListOf()

    val calls: List<Call> get() = seen.toList()

    val call: Call get() = seen.single()

    val body: String get() = checkNotNull(call.body).content.decodeToString()

    val catalog: Catalog = catalog(jsonSchemas()) {
        approvalPolicy = ApprovalPolicy.NEVER
        approvalGate = ApprovalGate { ApprovalDecision.Approved() }
    }

    init {
        val caller = OperationCaller { call ->
            seen += call
            answer(call)
        }
        val pets = contribution("pets") { operations(Pets.tools, caller, configure) }
        catalog.add(pets).shouldBeInstanceOf<Outcome.Success<Unit>>()
    }

    suspend fun outcome(tool: String, arguments: String = "{}"): CallOutcome<ToolReply> =
        catalog.call("pets_$tool", objectOf(arguments))

    suspend fun result(tool: String, arguments: String = "{}"): ToolResult {
        val answered = outcome(tool, arguments).shouldBeInstanceOf<CallOutcome.Answered<ToolReply>>()
        return answered.reply.shouldBeInstanceOf<ToolResult>()
    }

    suspend fun texts(tool: String): List<String> {
        val result = result(tool)
        return result.texts()
    }

    suspend fun failure(tool: String, arguments: String = "{}"): List<String> {
        val result = result(tool, arguments)
        check(result.isError) { "The tool did not fail" }
        return result.texts()
    }
}

fun ToolResult.texts(): List<String> = content.map { part -> part.shouldBeInstanceOf<Content.Text>().text }
