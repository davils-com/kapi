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

package com.davils.kapi.mcp.core.tool

/**
 * Declares a tool outside of a contribution, such as one several contributions share or a generator writes.
 *
 * @param name see [ToolDefinition.name].
 * @param block the declaration, which must set a handler.
 * @return the tool.
 * @throws com.davils.kore.core.validation.report.ValidationException if a name, a schema or a limit is violated, with
 * every violation and where it lies.
 * @since 2.3.0
 */
public fun tool(name: String, block: ToolBuilder.() -> Unit): Tool {
    val builder = ToolBuilder(name)
    builder.block()
    return builder.build()
}

/**
 * Builds hints that stand alone, such as for the description of a tool that becomes one later.
 *
 * @param block the hints; without any, a tool changes something and may destroy it.
 * @return the hints.
 * @throws com.davils.kore.core.validation.report.ValidationException if the hints contradict each other.
 * @since 2.3.0
 */
public fun toolHints(block: ToolHintsBuilder.() -> Unit): ToolHints {
    val builder = ToolHintsBuilder()
    builder.block()
    return builder.build()
}
