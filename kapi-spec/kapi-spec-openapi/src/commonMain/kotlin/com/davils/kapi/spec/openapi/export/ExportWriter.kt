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

package com.davils.kapi.spec.openapi.export

import com.davils.kaml.core.limit.YamlLimits
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kapi.spec.openapi.write.CompleteEdition
import com.davils.kapi.spec.openapi.write.Nodes
import com.davils.kapi.spec.openapi.write.Out
import com.davils.kapi.spec.openapi.write.SchemaKeywordWriter
import com.davils.kapi.spec.schema.JsonSchema
import com.davils.kapi.spec.schema.YamlConversion
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private val replaced: Set<String> =
    setOf(Keys.REQUIRED, Keys.DEPENDENT_REQUIRED, Keys.MIN_PROPERTIES)
private val nothing: JsonObject = JsonObject(mapOf(Keys.TYPE to JsonPrimitive("null")))

internal class ExportWriter(document: Document, private val names: ExportNames) {
    private val keywords: SchemaKeywordWriter = SchemaKeywordWriter(VersionFamily.V31)
    private val hidden: HiddenProperties = HiddenProperties(document)
    private val unions: UnionExport = UnionExport(names)
    private val writing = DeepRecursiveFunction<Place, JsonElement> { place -> element(place) }

    fun write(place: Place): JsonElement = writing(place)

    fun write(definition: Definition): JsonElement {
        val schema = checkNotNull(names.schemaOf(definition.name)) { "A definition of an export is a schema" }
        val base = (schema as? SchemaDefinition)?.takeIf { definition.isFamily }
        val discriminator = base?.discriminator ?: return write(Place(schema, definition.use))
        return unions.familyOf(definition, base, discriminator)
    }

    private suspend fun DeepRecursiveScope<Place, JsonElement>.element(place: Place): JsonElement =
        when (val schema = place.schema) {
            is FixedSchema -> JsonPrimitive(schema.isAccepting)
            is SchemaDefinition -> definition(schema, place)
        }

    private suspend fun DeepRecursiveScope<Place, JsonElement>.definition(
        schema: SchemaDefinition,
        place: Place,
    ): JsonElement {
        names.refuseDynamic(schema)
        val concealed = place.hidden + hidden.of(schema, place.use)
        val written = KeyedMap<String, JsonElement>()
        names.referenceOf(schema, place)?.let { text -> written[Keys.REFERENCE] = JsonPrimitive(text) }
        written.putAll(plain(schema).filterKeys { key -> key !in replaced })
        if (place.use != SchemaUse.Patch) written.putAll(demands(schema, concealed))
        val inner = place.copy(use = SchemaUse.Input).takeIf { place.use == SchemaUse.Patch } ?: place
        items(written, schema, inner)
        members(written = written, schema = schema, place = place, concealed = concealed)
        choices(written, schema, place.copy(hidden = concealed))
        return JsonObject(written)
    }

    private fun plain(schema: SchemaDefinition): JsonObject {
        val out = Out(CompleteEdition)
        out[Keys.TITLE] = schema.title
        out[Keys.DESCRIPTION] = schema.description
        keywords.typing(out, schema)
        keywords.constraints(out, schema)
        out.node(Keys.DEFAULT, schema.default?.let(Nodes::of))
        out.flag(Keys.DEPRECATED, schema.isDeprecated)
        out[Keys.CONTENT_ENCODING] = schema.contentEncoding
        out[Keys.CONTENT_MEDIA_TYPE] = schema.contentMediaType
        val node = out.build()
        val conversion = JsonSchema.json(node, maximumDepth = YamlLimits.HARD_DEPTH, maximumNodes = Int.MAX_VALUE)
        check(conversion is YamlConversion.Converted) { "A schema that was read is no JSON: $conversion" }
        return conversion.json.jsonObject
    }

    private fun demands(schema: SchemaDefinition, concealed: Set<String>): Map<String, JsonElement> {
        val required = schema.required.filter { name -> name !in concealed }
        val dependent = schema.dependentRequired.filterKeys { name -> name !in concealed }
        val shown = dependent.mapValues { [_, names] -> texts(names.filter { name -> name !in concealed }) }
        return buildMap {
            if (required.isNotEmpty()) put(Keys.REQUIRED, texts(required))
            if (shown.isNotEmpty()) put(Keys.DEPENDENT_REQUIRED, JsonObject(shown))
            schema.minProperties?.let { count -> put(Keys.MIN_PROPERTIES, JsonPrimitive(count)) }
        }
    }

    private suspend fun DeepRecursiveScope<Place, JsonElement>.items(
        written: MutableMap<String, JsonElement>,
        schema: SchemaDefinition,
        place: Place,
    ) {
        val single = listOf(
            Keys.ITEMS to schema.items,
            Keys.CONTAINS to schema.contains,
            Keys.UNEVALUATED_ITEMS to schema.unevaluatedItems,
            Keys.PROPERTY_NAMES to schema.propertyNames,
            Keys.CONTENT_SCHEMA to schema.contentSchema,
        )
        single.forEach { [key, nested] -> nested?.let { found -> written[key] = value(found, place) } }
        val listed = schema.prefixItems.map { nested -> value(nested, place) }
        if (listed.isNotEmpty()) written[Keys.PREFIX_ITEMS] = JsonArray(listed)
    }

    private suspend fun DeepRecursiveScope<Place, JsonElement>.members(
        written: MutableMap<String, JsonElement>,
        schema: SchemaDefinition,
        place: Place,
        concealed: Set<String>,
    ) {
        val shown = schema.properties.filterKeys { name -> name !in concealed }
        val named = listOf(
            Keys.PROPERTIES to shown,
            Keys.PATTERN_PROPERTIES to schema.patternProperties,
        )
        named.forEach { [key, nested] ->
            if (nested.isNotEmpty()) written[key] = mapping(nested) { found -> member(found, place) }
        }
        val others = listOf(
            Keys.ADDITIONAL_PROPERTIES to schema.additionalProperties,
            Keys.UNEVALUATED_PROPERTIES to schema.unevaluatedProperties,
        )
        others.forEach { [key, nested] -> nested?.let { found -> written[key] = member(found, place) } }
        val dependent = schema.dependentSchemas.takeIf { place.use != SchemaUse.Patch }.orEmpty()
        if (dependent.isNotEmpty()) {
            written[Keys.DEPENDENT_SCHEMAS] = mapping(dependent) { found ->
                callRecursive(Place(schema = found, use = place.use, hidden = concealed))
            }
        }
    }

    private suspend fun DeepRecursiveScope<Place, JsonElement>.choices(
        written: MutableMap<String, JsonElement>,
        schema: SchemaDefinition,
        place: Place,
    ) {
        val parts = schema.allOf.map { part -> callRecursive(place.copy(schema = part, isPart = true)) }
        if (parts.isNotEmpty()) written[Keys.ALL_OF] = JsonArray(parts)
        listOf(Keys.ANY_OF to schema.anyOf, Keys.ONE_OF to schema.oneOf).forEach { [key, choices] ->
            val alternatives = choices.map { choice ->
                val content = callRecursive(place.copy(schema = choice, isPart = unions.isTagged(schema)))
                unions.tagged(schema = schema, choice = choice, written = content)
            }
            if (alternatives.isNotEmpty()) written[unions.keyOf(schema, key)] = JsonArray(alternatives)
        }
        val tests = listOf(Keys.NOT to schema.not, Keys.IF to schema.condition)
        tests.forEach { [key, nested] -> nested?.let { found -> written[key] = value(found, place) } }
        val outcomes = listOf(Keys.THEN to schema.consequence, Keys.ELSE to schema.alternative)
        outcomes.forEach { [key, nested] ->
            nested?.let { found -> written[key] = callRecursive(place.copy(schema = found, isPart = false)) }
        }
    }

    private suspend fun DeepRecursiveScope<Place, JsonElement>.value(schema: Schema, place: Place): JsonElement =
        callRecursive(Place(schema, place.use))

    private suspend fun DeepRecursiveScope<Place, JsonElement>.member(schema: Schema, place: Place): JsonElement {
        val written = value(schema, place)
        val isRemovable = place.use == SchemaUse.Patch && schema is SchemaDefinition
        val removable = JsonObject(mapOf(Keys.ANY_OF to JsonArray(listOf(written, nothing))))
        return removable.takeIf { isRemovable } ?: written
    }

    private inline fun mapping(schemas: Map<String, Schema>, write: (Schema) -> JsonElement): JsonObject {
        val written = KeyedMap<String, JsonElement>()
        schemas.forEach { [name, schema] -> written[name] = write(schema) }
        return JsonObject(written)
    }

    private fun texts(values: List<String>): JsonArray = JsonArray(values.map(::JsonPrimitive))
}
