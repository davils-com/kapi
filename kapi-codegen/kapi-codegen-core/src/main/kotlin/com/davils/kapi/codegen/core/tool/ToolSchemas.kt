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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.tool.plan.ToolArgument
import com.davils.kapi.codegen.core.tool.plan.ToolSchema
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.export.SchemaExport
import com.davils.kapi.spec.openapi.export.SchemaUse
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val TYPE: String = "type"
private const val DESCRIPTION: String = "description"
private const val PROPERTIES: String = "properties"
private const val REQUIRED: String = "required"
private const val RESULT: String = "result"
private const val DEFINITIONS: String = $$"$defs"
private const val MOST_VALUES: Int = 20_000
private const val MOST_LEVELS: Int = 64
private val anything: ToolSchema = ToolSchema(JsonObject(emptyMap()), emptyList())
private val objectType: Pair<String, JsonElement> = TYPE to JsonPrimitive("object")

@OptIn(DavilsInternal::class)
internal class ToolSchemas(document: Document) {
    private val export: SchemaExport = SchemaExport(document)

    fun write(schema: Schema?, use: SchemaUse, problems: ToolProblems): ToolSchema {
        if (schema == null) return anything
        val written = export.write(schema, use)
        written.refusals.forEach { refusal -> problems.add(refusal.message, refusal.location) }
        return ToolSchema(written.content, written.definitions)
    }

    fun described(schema: ToolSchema, description: String?): ToolSchema {
        val members = opened(schema.content)
        val isKept = DESCRIPTION in members || description.isNullOrBlank()
        if (isKept) return schema
        return schema.copy(content = JsonObject(members + (DESCRIPTION to JsonPrimitive(description))))
    }

    fun input(arguments: List<ToolArgument>): ToolSchema {
        val properties = arguments.associate { argument -> argument.name to argument.schema.content }
        val required = arguments.filter(ToolArgument::isRequired).map { argument -> JsonPrimitive(argument.name) }
        val optional = listOf(
            PROPERTIES to JsonObject(properties).takeIf { properties.isNotEmpty() },
            REQUIRED to JsonArray(required).takeIf { required.isNotEmpty() },
        )
        val present = optional.mapNotNull { [key, value] -> value?.let { found -> key to found } }
        val closed = "additionalProperties" to JsonPrimitive(false)
        return ToolSchema(
            JsonObject(mapOf(objectType) + present + closed),
            definitionsOf(arguments.map(ToolArgument::schema)),
        )
    }

    fun result(schemas: List<ToolSchema>, isWrapped: Boolean): ToolSchema {
        val contents = schemas.map(ToolSchema::content)
        val single = contents.singleOrNull() ?: JsonObject(mapOf("anyOf" to JsonArray(contents)))
        val wrapped = mapOf(
            PROPERTIES to JsonObject(mapOf(RESULT to single)),
            REQUIRED to JsonArray(listOf(JsonPrimitive(RESULT))),
        )
        val members = wrapped.takeIf { isWrapped } ?: single.jsonObject
        return ToolSchema(JsonObject(mapOf(objectType) + members), definitionsOf(schemas))
    }

    fun isTooLarge(schema: ToolSchema, use: SchemaUse): Boolean {
        val shared = export.definitions(use)
        val used = schema.definitions.associateWith { name -> shared.getValue(name) }
        val whole = JsonObject(mapOf(DEFINITIONS to JsonObject(used), PROPERTIES to schema.content))
        return !isWithin(level = listOf(whole), values = MOST_VALUES, levels = MOST_LEVELS)
    }

    fun definitions(input: Set<String>, output: Set<String>): String {
        val sections = mapOf(
            "input" to JsonObject(export.definitions(SchemaUse.Input).filterKeys { name -> name in input }),
            "output" to JsonObject(export.definitions(SchemaUse.Output).filterKeys { name -> name in output }),
        )
        return Json.encodeToString(JsonObject.serializer(), JsonObject(sections))
    }

    private fun definitionsOf(schemas: List<ToolSchema>): List<String> =
        schemas.flatMapTo(sortedSetOf(), ToolSchema::definitions).toList()

    private fun opened(content: JsonElement): JsonObject {
        val refusing = mapOf("not" to JsonObject(emptyMap())).takeIf { content == JsonPrimitive(false) }
        return content as? JsonObject ?: JsonObject(refusing.orEmpty())
    }

    private tailrec fun isWithin(level: List<JsonElement>, values: Int, levels: Int): Boolean {
        val isBroken = level.size > values || levels == 0
        if (level.isEmpty() || isBroken) return level.isEmpty()
        return isWithin(level = level.flatMap(::childrenOf), values = values - level.size, levels = levels - 1)
    }

    private fun childrenOf(value: JsonElement): Collection<JsonElement> = when (value) {
        is JsonObject -> value.values
        is JsonArray -> value
        is JsonPrimitive -> emptyList()
    }
}
