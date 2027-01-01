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

package com.davils.kapi.mcp.testing.fixture

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CatalogSettingsBuilder
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val WRITE: String = "files_write"

internal const val WRITTEN: String = "written"

internal const val APPROVER: String = "grace"

internal val given: JsonObject = JsonObject(mapOf("path" to JsonPrimitive("a.txt")))

private val anything: SchemaCompiler = SchemaCompiler { Outcome.Success(SchemaCheck { emptyList() }) }

internal fun textOf(reply: ToolReply?): String? {
    val content = (reply as? ToolResult)?.content.orEmpty()
    return (content.singleOrNull() as? Content.Text)?.text
}

internal fun catalogOf(configure: CatalogSettingsBuilder.() -> Unit = {}): Catalog {
    val catalog = catalog(anything, configure)
    val added = catalog.add(contribution("files") { tool("write") { handle { ToolResult.text(WRITTEN) } } })
    check(added is Outcome.Success) { "The catalog refused the tool" }
    return catalog
}
