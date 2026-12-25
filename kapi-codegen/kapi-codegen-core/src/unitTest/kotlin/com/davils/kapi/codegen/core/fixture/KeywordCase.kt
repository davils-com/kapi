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

package com.davils.kapi.codegen.core.fixture

import com.davils.kapi.codegen.core.model.SchemaKeywords
import com.davils.kapi.runtime.core.negotiation.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val PROPERTY: String = "on a property"

private const val ITEM: String = "on an item"

private val names: Regex = Regex(""""(\w+)":""")

private val catalogue: Set<String> = SchemaKeywords.shapes + SchemaKeywords.limits + SchemaKeywords.conditions

private val nothing: JsonObject = objectOf("type" to JsonPrimitive("null"))

private fun namesIn(rule: String): Set<String> {
    val matches = names.findAll(rule)
    return matches.map { match -> match.groupValues.last() }.toSet()
}

private fun objectOf(vararg entries: Pair<String, JsonElement>): JsonObject = JsonObject(entries.toMap())

private fun listOfAll(vararg items: JsonElement): JsonArray = JsonArray(items.toList())

internal class KeywordCase(val keyword: String, base: String, rule: String, val broken: String) {
    val reported: Set<String> = catalogue.intersect(namesIn(rule)) + keyword

    private val baseName: String = "Base" + keyword.replaceFirstChar(Char::uppercase)

    private val toBase: JsonObject = objectOf($$"$ref" to JsonPrimitive("#/components/schemas/$baseName"))

    private val base: JsonObject = Json.parseToJsonElement(base).jsonObject

    private val rule: JsonObject = Json.parseToJsonElement(rule).jsonObject

    private val places: Map<String, JsonObject>
        get() = mapOf(
            "directly" to JsonObject(this.base + this.rule),
            $$"beside $ref" to JsonObject(toBase + this.rule),
            "beside allOf" to JsonObject(objectOf("allOf" to listOfAll(toBase)) + this.rule),
            "in allOf" to objectOf("allOf" to listOfAll(toBase, this.rule)),
            "beside oneOf with null" to JsonObject(objectOf("oneOf" to listOfAll(toBase, nothing)) + this.rule),
            "beside anyOf with null" to JsonObject(objectOf("anyOf" to listOfAll(toBase, nothing)) + this.rule),
            PROPERTY to owner(JsonObject(this.base + this.rule)),
            PROPERTY + $$" beside $ref" to owner(JsonObject(toBase + this.rule)),
            ITEM to objectOf("type" to JsonPrimitive("array"), "items" to JsonObject(this.base + this.rule)),
        )

    val component: Pair<String, String> get() = baseName to base.toString()

    fun placesIn(mediaType: MediaType): Map<String, JsonObject> {
        if (mediaType == MediaType.Json) return places
        val isObject = broken.startsWith('{')
        return places.filterKeys { place -> !place.startsWith(ITEM) && place.startsWith(PROPERTY) != isObject }
    }

    fun document(schema: JsonObject, mediaType: MediaType): BodyDocument =
        BodyDocument(mapOf("Probe" to schema.toString(), component), mediaType.essence)

    fun broken(place: String): String {
        val wrappers = mapOf(PROPERTY to """{"value":$broken}""", ITEM to "[$broken]")
        val wrapped = wrappers.filterKeys { prefix -> place.startsWith(prefix) }
        return wrapped.values.firstOrNull() ?: broken
    }

    private fun owner(schema: JsonObject): JsonObject =
        objectOf("type" to JsonPrimitive("object"), "properties" to objectOf("value" to schema))
}
