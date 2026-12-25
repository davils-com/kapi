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

package com.davils.kapi.spec.openapi.read.schema

import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.model.schema.FixedSchemaBuilder
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinitionBuilder
import com.davils.kapi.spec.openapi.read.Cursor
import com.davils.kapi.spec.openapi.read.Entry
import com.davils.kapi.spec.openapi.read.read
import com.davils.kapi.spec.openapi.read.reference.References
import com.davils.kapi.spec.openapi.read.reference.SchemaBases
import com.davils.kapi.spec.openapi.read.shape.Fields
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kapi.spec.openapi.read.shape.ObjectShape
import com.davils.kapi.spec.openapi.read.shape.Shapes
import com.davils.kore.core.annotation.DavilsInternal

internal object SchemaReader {
    private val shapes: Map<VersionFamily, ObjectShape> = mapOf(
        VersionFamily.V30 to Shapes.schema30,
        VersionFamily.V31 to Shapes.schema31,
        VersionFamily.V32 to Shapes.schema31,
    )

    private val reading = DeepRecursiveFunction<Cursor, Schema> { cursor -> schema(cursor) }

    fun read(cursor: Cursor): Schema = reading(cursor)

    private suspend fun DeepRecursiveScope<Cursor, Schema>.schema(cursor: Cursor): Schema {
        val known = cursor.scope.elements.find(cursor.document.uri, cursor.place) as? Schema
        return known ?: unknown(cursor)
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.unknown(cursor: Cursor): Schema {
        val isAccepting = cursor.flag() ?: return definition(cursor)
        val builder = FixedSchemaBuilder()
        builder.location = cursor.location
        builder.isAccepting = isAccepting
        val schema = builder.build()
        cursor.scope.elements.add(schema)
        return schema
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.definition(written: Cursor): Schema {
        val cursor = SchemaBases.entered(References.alone(written))
        val shape = shapes.getValue(cursor.scope.family)
        return cursor.read(shape, SchemaDefinitionBuilder()) { fields ->
            definitions.putAll(named(fields.entries(Keys.DEFINITIONS)))
            SchemaIdentity.fill(this, fields)
            SchemaConstraints.fill(this, fields)
            arrays(this, fields)
            objects(this, fields)
            composition(this, fields)
            SchemaAnnotations.fill(this, fields)
        }
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.arrays(builder: SchemaDefinitionBuilder, fields: Fields) {
        builder.items = schema(fields, Keys.ITEMS)
        builder.prefixItems.addAll(schemas(fields.items(Keys.PREFIX_ITEMS)))
        builder.contains = schema(fields, Keys.CONTAINS)
        builder.unevaluatedItems = schema(fields, Keys.UNEVALUATED_ITEMS)
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.objects(builder: SchemaDefinitionBuilder, fields: Fields) {
        builder.properties.putAll(named(fields.entries(Keys.PROPERTIES)))
        builder.patternProperties.putAll(named(fields.entries(Keys.PATTERN_PROPERTIES)))
        builder.additionalProperties = schema(fields, Keys.ADDITIONAL_PROPERTIES)
        builder.propertyNames = schema(fields, Keys.PROPERTY_NAMES)
        builder.dependentSchemas.putAll(named(fields.entries(Keys.DEPENDENT_SCHEMAS)))
        builder.unevaluatedProperties = schema(fields, Keys.UNEVALUATED_PROPERTIES)
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.composition(
        builder: SchemaDefinitionBuilder,
        fields: Fields,
    ) {
        builder.allOf.addAll(schemas(fields.items(Keys.ALL_OF)))
        builder.anyOf.addAll(schemas(fields.items(Keys.ANY_OF)))
        builder.oneOf.addAll(schemas(fields.items(Keys.ONE_OF)))
        builder.not = schema(fields, Keys.NOT)
        builder.condition = schema(fields, Keys.IF)
        builder.consequence = schema(fields, Keys.THEN)
        builder.alternative = schema(fields, Keys.ELSE)
        builder.contentSchema = schema(fields, Keys.CONTENT_SCHEMA)
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.schema(fields: Fields, name: String): Schema? {
        val cursor = fields.cursor(name) ?: return null
        return callRecursive(cursor)
    }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.schemas(cursors: List<Cursor>): List<Schema> =
        cursors.map { cursor -> callRecursive(cursor) }

    private suspend fun DeepRecursiveScope<Cursor, Schema>.named(entries: List<Entry>): Map<String, Schema> {
        val read = entries.map { entry -> entry.key to callRecursive(entry.value) }
        return read.toKeyedMap()
    }
}
