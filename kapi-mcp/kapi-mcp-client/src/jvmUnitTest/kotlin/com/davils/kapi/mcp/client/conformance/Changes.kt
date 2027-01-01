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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import java.util.concurrent.atomic.AtomicInteger

internal class Changes(private val catalog: Catalog) {
    private val tools: AtomicInteger = AtomicInteger()

    private val prompts: AtomicInteger = AtomicInteger()

    fun offer() {
        check(catalog.add(contributed()) == Outcome.Success(Unit)) { "The changes could not be offered" }
    }

    private fun changed(count: AtomicInteger): ToolResult {
        count.incrementAndGet()
        val replaced = catalog.replace(contributed())
        return ToolResult.text(replaced.toString())
    }

    private fun contributed(): Contribution = contribution("changes") {
        mapOf("test_trigger_tool_change" to tools, "test_trigger_prompt_change" to prompts).forEach { [name, count] ->
            tool(name) {
                description = "Changes what the server offers"
                hints { isReadOnly = true }
                handle { changed(count) }
            }
        }
        tool("changed_${tools.get()}") {
            description = "Is replaced by every change"
            hints { isReadOnly = true }
            handle { ToolResult.text("changed") }
        }
        prompt("changed_${prompts.get()}") {
            description = "Is replaced by every change"
            render { PromptResult(listOf(PromptMessage.user("changed"))) }
        }
    }
}
