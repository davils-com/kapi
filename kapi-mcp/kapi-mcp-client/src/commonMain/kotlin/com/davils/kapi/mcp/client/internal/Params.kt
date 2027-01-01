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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.protocol.core.MetaKeys
import com.davils.kapi.mcp.protocol.core.json.LogJson
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val NAME: String = "name"

private const val ARGUMENTS: String = "arguments"

private const val META: String = "_meta"

@OptIn(DavilsInternal::class)
internal object Params {
    fun call(name: String, arguments: JsonObject, context: CallContext): JsonObject =
        withDepth(mapOf(NAME to JsonPrimitive(name), ARGUMENTS to arguments), context)

    fun read(uri: String, context: CallContext): JsonObject = withDepth(texts(mapOf("uri" to uri)), context)

    fun render(name: String, arguments: Map<String, String>, context: CallContext): JsonObject =
        withDepth(mapOf(NAME to JsonPrimitive(name), ARGUMENTS to texts(arguments)), context)

    fun complete(query: CompletionQuery, context: CallContext): JsonObject {
        val asked = mapOf(
            "ref" to referenceOf(query.target),
            "argument" to texts(mapOf(NAME to query.argument, "value" to query.value)),
        )
        val resolved = mapOf("context" to JsonObject(mapOf(ARGUMENTS to texts(query.resolved))))
        val known = resolved.takeUnless { query.resolved.isEmpty() }
        return withDepth(asked + known.orEmpty(), context)
    }

    fun logging(params: JsonObject, level: LogLevel): JsonObject {
        val meta = (params[META] as? JsonObject).orEmpty()
        val leveled = meta + (MetaKeys.LOG_LEVEL to JsonPrimitive(LogJson.nameOf(level)))
        return JsonObject(params + (META to JsonObject(leveled)))
    }

    private fun referenceOf(target: CompletionTarget): JsonObject = when (target) {
        is CompletionTarget.Prompt -> texts(mapOf("type" to "ref/prompt", NAME to target.name))
        is CompletionTarget.Template -> texts(mapOf("type" to "ref/resource", "uri" to target.uriTemplate))
    }

    private fun texts(members: Map<String, String>): JsonObject {
        val primitives = members.mapValues { [_, text] -> JsonPrimitive(text) }
        return JsonObject(primitives)
    }

    private fun withDepth(members: Map<String, JsonElement>, context: CallContext): JsonObject {
        val depth = JsonObject(mapOf(MetaKeys.DEPTH to JsonPrimitive(context.depth)))
        val meta = mapOf(META to depth).takeIf { context.depth > 0 }
        return JsonObject(members + meta.orEmpty())
    }
}
