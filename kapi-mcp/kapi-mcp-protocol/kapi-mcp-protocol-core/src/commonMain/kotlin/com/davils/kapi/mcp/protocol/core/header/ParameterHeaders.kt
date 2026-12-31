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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.core.header

import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val KEYWORD: String = "x-mcp-header"

private const val PROPERTIES: String = "properties"

private val types: Set<String> = setOf("string", "integer", "boolean")

/**
 * Finds the arguments a tool wants repeated in header fields.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ParameterHeaders {
    /**
     * Reads `x-mcp-header` in the schema of a tool.
     *
     * @param schema the schema of the arguments.
     * @return the fields, or what is wrong with them; a client leaves such a tool out.
     * @since 2.3.0
     */
    public fun of(schema: JsonObject): Outcome<List<ParameterHeader>, String> {
        val found = mutableListOf<Found>()
        val reached = reached(schema, emptyList(), found)
        val names = found.map { entry -> entry.name.orEmpty().lowercase() }
        val problem = "$KEYWORD must be a token on a string, an integer or a boolean".takeIf { found.any(::isBroken) }
            ?: "$KEYWORD must differ from field to field".takeIf { names.toSet().size != names.size }
            ?: "$KEYWORD must stand on a property of an object".takeIf { countIn(schema) != reached }
        return problem?.let { message -> Outcome.Failure(message) } ?: Outcome.Success(found.map(::headerOf))
    }

    private fun reached(schema: JsonObject, path: List<String>, found: MutableList<Found>): Int {
        val properties = schema[PROPERTIES] as? JsonObject ?: return 0
        return properties.entries.sumOf { [name, property] ->
            val members = property as? JsonObject
            val own = members?.get(KEYWORD)?.let { value ->
                found += Found(value.textOrNull(), path + name, members["type"]?.textOrNull())
                1
            }
            (own ?: 0) + (members?.let { nested -> reached(nested, path + name, found) } ?: 0)
        }
    }

    private fun countIn(value: JsonElement): Int = when (value) {
        is JsonObject -> {
            value.entries.sumOf { [name, member] ->
                1.takeIf { name == KEYWORD && member.textOrNull() != null } ?: countIn(member)
            }
        }

        is JsonArray -> {
            value.sumOf(::countIn)
        }

        is JsonPrimitive -> {
            0
        }
    }

    private fun isBroken(entry: Found): Boolean =
        entry.name == null || !FieldSyntax.isToken(entry.name) || entry.type !in types

    private fun headerOf(entry: Found): ParameterHeader =
        ParameterHeader(HeaderNames.PARAMETER_PREFIX + entry.name.orEmpty(), entry.path)

    private data class Found(val name: String?, val path: List<String>, val type: String?)
}
