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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CatalogSettingsBuilder
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.serverProfile
import com.davils.kore.core.outcome.Outcome
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal const val ECHO: String = "t_echo"

internal const val DELETE: String = "t_delete"

internal const val FAIL: String = "t_fail"

internal const val WAIT: String = "t_wait"

internal const val COUNT: String = "t_count"

internal const val ASK: String = "t_ask"

internal const val WHOAMI: String = "t_whoami"

internal const val GREET: String = "t_greet"

internal const val NOTE: String = "note://today"

internal const val HIDDEN_DETAIL: String = "a detail nobody may see"

private const val STEPS: Double = 2.0

private const val TEXT_SCHEMA: String =
    """{"type":"object","properties":{"text":{"type":"string","x-mcp-header":"Text"}},"required":["text"]}"""

internal val profile: ServerProfile = serverProfile(name = "notes", version = "1.0") { instructions = "Be brief." }

internal fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun toolsOf(waiting: Waiting = Waiting()): Contribution = contribution("t") {
    instructions = "Notes are short."
    reading(name = "echo", schema = TEXT_SCHEMA) { call -> ToolResult.text(textOf(call)) }
    reading("fail") { error(HIDDEN_DETAIL) }
    reading("wait") { waiting.run() }
    reading("count") { call ->
        call.context.progress(done = 1.0, total = STEPS, message = "half")
        call.context.progress(done = 1.0)
        call.context.progress(done = STEPS)
        ToolResult.structured(objectOf("""{"done":2}"""))
    }
    reading("ask") { call -> nameIn(call.context)?.let { name -> ToolResult.text(name) } ?: unanswered }
    reading("whoami") { call -> ToolResult.text(call.context.caller.toString()) }
    tool("delete") { handle { ToolResult.text("deleted") } }
    notes()
}

internal val question: InputRequest = InputRequest.Form(
    key = "name",
    message = "Which name?",
    schema = objectOf("""{"type":"object","properties":{"name":{"type":"string"}}}"""),
)

internal fun catalogOf(
    vararg contributions: Contribution = arrayOf(toolsOf()),
    block: CatalogSettingsBuilder.() -> Unit = {},
): Catalog {
    val catalog = catalog(jsonSchemas(), block)
    contributions.forEach { contribution -> catalog.add(contribution) shouldBe Outcome.Success(Unit) }
    return catalog
}

private fun ContributionBuilder.reading(name: String, schema: String? = null, run: suspend (ToolCall) -> ToolReply) {
    tool(name) {
        schema?.let { text -> input = objectOf(text) }
        hints { isReadOnly = true }
        handle { call -> run(call) }
    }
}

private fun ContributionBuilder.notes() {
    resource(uri = NOTE, name = "today") {
        read { request -> ResourceResult(listOf(ResourceContents.Text(uri = request.uri, text = "Buy milk"))) }
    }
    template(uriTemplate = "note://day/{day}", name = "day") {
        read { request ->
            val text = "Note of ${request.variables["day"]}"
            ResourceResult(listOf(ResourceContents.Text(request.uri, text))).takeIf { "missing" !in request.uri }
                ?: ResourceMissing
        }
        complete { request ->
            request.context.progress(1.0)
            Completion(listOf(request.value + "day"))
        }
    }
    resource(uri = "note://asking", name = "asking") {
        read { request ->
            val text = nameIn(request.context)?.let { name -> ResourceContents.Text(uri = request.uri, text = name) }
            text?.let { contents -> ResourceResult(listOf(contents)) } ?: unanswered
        }
    }
    prompt("greet") {
        argument("name") { isRequired = true }
        render { request ->
            PromptResult(listOf(PromptMessage(Audience.User, Content.Text("Hello ${request.arguments["name"]}"))))
        }
    }
    prompt("asking") {
        render { request ->
            val text = nameIn(request.context)?.let { name -> PromptMessage(Audience.User, Content.Text(name)) }
            text?.let { message -> PromptResult(listOf(message)) } ?: unanswered
        }
    }
}

private fun textOf(call: ToolCall): String {
    val text = call.arguments.getValue("text")
    return text.jsonPrimitive.content
}
