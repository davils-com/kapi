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

import com.davils.kapi.spec.openapi.model.schema.Discriminator
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

internal class UnionExport(private val names: ExportNames) {
    fun isTagged(schema: SchemaDefinition): Boolean = schema.discriminator != null

    fun keyOf(schema: SchemaDefinition, key: String): String =
        schema.discriminator?.let { discriminator -> keyOf(discriminator, key) } ?: key

    fun tagged(schema: SchemaDefinition, choice: Schema, written: JsonElement): JsonElement {
        val discriminator = schema.discriminator?.takeUnless(::isOpen)
        val member = names.referenceIn(choice)?.let { reference -> names.nameOf(reference.target) }
        if (discriminator == null || member == null) return written
        val content = written.jsonObject
        val constraint = constraint(discriminator, names.tagsOf(schema, discriminator, member))
        return JsonObject(content + constraint.filterKeys { key -> key !in content })
    }

    fun familyOf(definition: Definition, base: SchemaDefinition, discriminator: Discriminator): JsonElement {
        val members = names.membersOf(definition.name, discriminator, base).map { member ->
            val text = names.referenceTo(Definition(name = member, use = definition.use, isFamily = false))
            val constraint = constraint(discriminator, names.tagsOf(base, discriminator, member))
            val reference = JsonObject(mapOf(Keys.REFERENCE to JsonPrimitive(text)))
            reference.takeIf { isOpen(discriminator) } ?: JsonObject(reference + constraint)
        }
        return JsonObject(mapOf(keyOf(discriminator, Keys.ONE_OF) to JsonArray(members)))
    }

    private fun isOpen(discriminator: Discriminator): Boolean = discriminator.defaultMapping != null

    private fun keyOf(discriminator: Discriminator, key: String): String =
        Keys.ANY_OF.takeIf { isOpen(discriminator) } ?: key

    private fun constraint(discriminator: Discriminator, tags: List<String>): Map<String, JsonElement> {
        val values = tags.map(::JsonPrimitive)
        val single = values.singleOrNull()?.let { value -> Keys.CONST to value }
        val allowed = JsonObject(mapOf(single ?: (Keys.ENUM to JsonArray(values))))
        val name = discriminator.propertyName
        return mapOf(
            Keys.PROPERTIES to JsonObject(mapOf(name to allowed)),
            Keys.REQUIRED to JsonArray(listOf(JsonPrimitive(name))),
        )
    }
}
