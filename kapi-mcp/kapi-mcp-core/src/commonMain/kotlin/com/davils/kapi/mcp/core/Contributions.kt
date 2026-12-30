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

package com.davils.kapi.mcp.core

/**
 * Declares what one part of an application adds to a catalog.
 * ```
 * val files = contribution("files") {
 *     tool("read-file") {
 *         description = "Reads a text file of the project."
 *         hints { isReadOnly = true }
 *         handle { call -> ToolResult.text(textOf(call.arguments)) }
 *     }
 * }
 * ```
 *
 * @param namespace see [Contribution.namespace].
 * @param block the declaration.
 * @return the contribution.
 * @throws com.davils.kore.core.validation.report.ValidationException if a name, a schema or a limit is violated, with
 * every violation and where it lies.
 * @since 2.3.0
 */
public fun contribution(namespace: String, block: ContributionBuilder.() -> Unit): Contribution {
    val builder = ContributionBuilder(namespace)
    builder.block()
    return builder.build()
}
