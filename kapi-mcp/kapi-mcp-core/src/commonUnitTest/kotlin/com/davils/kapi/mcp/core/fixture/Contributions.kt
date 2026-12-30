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

package com.davils.kapi.mcp.core.fixture

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CatalogSettingsBuilder
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolBuilder
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.outcome.Outcome
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

const val FILES: String = "files"

const val READ: String = "files_read"

const val DELETE: String = "files_delete"

fun ContributionBuilder.reading(
    name: String = "read",
    block: ToolBuilder.() -> Unit = {},
    handler: suspend (ToolCall) -> ToolReply,
) {
    tool(name) {
        hints { isReadOnly = true }
        block()
        handle(handler)
    }
}

fun files(handler: suspend (ToolCall) -> ToolReply = { ToolResult.text("done") }): Contribution = contribution(FILES) {
    reading(handler = handler)
    tool("delete") { handle(handler) }
}

fun catalogOf(vararg contributions: Contribution, block: CatalogSettingsBuilder.() -> Unit = {}): Catalog {
    val catalog = catalog(requiringSchemas, block)
    contributions.forEach { contribution -> catalog.add(contribution) shouldBe Outcome.Success(Unit) }
    return catalog
}

fun <R : Any> CallOutcome<R>.reply(): R = shouldBeInstanceOf<CallOutcome.Answered<R>>().reply

fun CallOutcome<ToolReply>.text(): String {
    val result = reply().shouldBeInstanceOf<ToolResult>()
    return result.content
        .single()
        .shouldBeInstanceOf<Content.Text>()
        .text
}

fun invalid(vararg problems: Pair<String, String>): CallOutcome<Nothing> = CallOutcome.Invalid(
    problems.map { [pointer, message] -> ArgumentProblem(pointer = pointer, message = message) },
)
