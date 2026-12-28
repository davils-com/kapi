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

package com.davils.kapi.spec.openapi.fixture

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.matchers.collections.shouldBeEmpty
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val PATHS: String = "paths"

private const val OPERATIONS: String = "operations"

private const val USES: String = "uses"

private const val ADDITIONAL: String = "additionalOperations"

internal class Bundled(document: Document, names: Set<String>? = null) {
    private val refused: MutableList<String> = mutableListOf()

    val refusals: List<String> get() = refused.toList()

    val text: String = OpenApi.bundle(document, placesOf(document, names)) { message, _ -> refused += message }

    private val envelope: JsonObject = Json.parseToJsonElement(text).jsonObject

    val whole: JsonObject get() = envelope.getValue("document").jsonObject

    fun at(vararg names: String): JsonElement? =
        names.fold(whole as JsonElement?) { parent, name -> (parent as? JsonObject)?.get(name) }

    fun components(kind: String): Set<String> {
        val section = at("components", kind) as? JsonObject
        return section.orEmpty().keys
    }

    fun schemas(): Set<String> = components("schemas")

    fun usesOf(operation: String): List<String> = textsOf(described(operation).getValue(USES))

    fun placeOf(operation: String): List<String> = textsOf(described(operation).getValue("place"))

    fun usesOfComponent(key: String): List<String> {
        val uses = envelope.getValue(USES).jsonObject
        return uses[key]?.let(::textsOf).orEmpty()
    }

    suspend fun readBack(): Document {
        refusals.shouldBeEmpty()
        val reading = OpenApi.reader().read(Source.Text(whole.toString(), petstoreUri))
        reading.errors().shouldBeEmpty()
        return reading.document()
    }

    private fun described(operation: String): JsonObject {
        val operations = envelope.getValue(OPERATIONS).jsonObject
        return operations.getValue(operation).jsonObject
    }

    private fun textsOf(array: JsonElement): List<String> = array.jsonArray.map { value -> value.jsonPrimitive.content }

    private fun placesOf(document: Document, names: Set<String>?): Map<String, JsonPointer> {
        val items = document.paths?.items.orEmpty()
        val places = items.flatMap { [template, item] -> placesOf(template.value, document.resolve(item)) }
        return places.filter { [name, _] -> names == null || name in names }.toMap()
    }

    private fun placesOf(template: String, item: PathItem): List<Pair<String, JsonPointer>> {
        val standard = item.operations.map { [method, operation] ->
            val pointer = JsonPointer.of(PATHS, template, method.keyword)
            (operation.operationId ?: pointer.text) to pointer
        }
        val additional = item.additionalOperations.map { [method, operation] ->
            val pointer = JsonPointer.of(PATHS, template, ADDITIONAL, method)
            (operation.operationId ?: pointer.text) to pointer
        }
        return standard + additional
    }
}
