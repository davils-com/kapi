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

package com.davils.kapi.spec.asyncapi.read

import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.diagnostic.shown
import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.asyncapi.model.schema.SchemaBuilder
import com.davils.kapi.spec.asyncapi.model.schema.SchemaFormat
import com.davils.kapi.spec.asyncapi.read.reference.ReferenceKind
import com.davils.kapi.spec.asyncapi.read.reference.References
import com.davils.kapi.spec.asyncapi.read.shape.FieldKind
import com.davils.kapi.spec.asyncapi.read.shape.Fields
import com.davils.kapi.spec.asyncapi.read.shape.Keys
import com.davils.kapi.spec.asyncapi.read.shape.Shapes
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.annotation.DavilsInternal

internal object SchemaReader {
    private val data: Set<String> = setOf("const", "enum", "default", "examples", "example")

    private val names: Set<String> = setOf(
        "properties",
        "patternProperties",
        "definitions",
        $$"$defs",
        "dependencies",
        "dependentSchemas",
    )

    private val resolvable: Set<SchemaFormat> = setOf(
        SchemaFormat.AsyncApi,
        SchemaFormat.JsonSchema,
        SchemaFormat.OpenApi,
    )

    private val scanning = DeepRecursiveFunction<Scan, Unit> { scan -> scan(scan) }

    fun slot(fields: Fields, name: String): Referable<Schema>? =
        fields.cursor(name)?.referable(ReferenceKind.Schema, ::schema)

    fun schema(cursor: Cursor): Schema? {
        val isMultiFormat = cursor.entries().any { entry -> entry.key == Keys.SCHEMA_FORMAT }
        if (isMultiFormat) return multiFormat(cursor)
        return plain(cursor)
    }

    private fun plain(cursor: Cursor): Schema? {
        if (!FieldKind.Schema.accepts(cursor.node)) {
            cursor.report(DiagnosticCodes.FIELD_TYPE, "A schema must be an object or a boolean")
            return null
        }
        nested(cursor, isNameMap = false)
        val builder = SchemaBuilder()
        builder.location = cursor.location
        builder.definition = Values.of(cursor)
        return builder.build()
    }

    private fun multiFormat(cursor: Cursor): Schema = cursor.read(Shapes.multiFormatSchema, SchemaBuilder()) { fields ->
        val written = fields.text(Keys.SCHEMA_FORMAT)
        schemaFormat = written
        written?.let { text -> format = formatOf(fields, text) }
        val body = fields.cursor(Keys.SCHEMA)
        body?.let { declared -> definition = Values.of(declared) }
        body?.takeIf { format in resolvable }?.let { declared -> nested(declared, isNameMap = false) }
    }

    private fun formatOf(fields: Fields, text: String): SchemaFormat {
        val format = SchemaFormats.of(text)
        if (format == SchemaFormat.Unknown) {
            val message = "The schema format ${shown(text)} is unknown to kapi, the schema is kept as it was written"
            fields.report(Keys.SCHEMA_FORMAT, DiagnosticCodes.SCHEMA_FORMAT_UNKNOWN, message)
        }
        return format
    }

    private fun nested(cursor: Cursor, isNameMap: Boolean) {
        scanning(Scan(cursor = cursor, isNameMap = isNameMap))
    }

    private suspend fun DeepRecursiveScope<Scan, Unit>.scan(scan: Scan) {
        val entries = scan.cursor.entries()
        val isReference = !scan.isNameMap && entries.any(References::isNested)
        if (isReference) {
            References.read(scan.cursor, ReferenceKind.Schema)
            return
        }
        val schemas = entries.filterNot { entry -> !scan.isNameMap && entry.key in data }
        schemas.forEach { entry ->
            callRecursive(Scan(cursor = entry.value, isNameMap = !scan.isNameMap && entry.key in names))
        }
        scan.cursor.items().forEach { item -> callRecursive(Scan(cursor = item, isNameMap = false)) }
    }

    private data class Scan(val cursor: Cursor, val isNameMap: Boolean)
}
