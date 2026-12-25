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

private const val EXTENSION: String = "x-"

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

    fun schema(cursor: Cursor): Schema? = schema(cursor, SchemaFormat.AsyncApi)

    fun schema(cursor: Cursor, format: SchemaFormat): Schema? {
        val isMultiFormat = cursor.entries().any { entry -> entry.key == Keys.SCHEMA_FORMAT }
        if (isMultiFormat) return multiFormat(cursor)
        return plain(cursor, format)
    }

    private fun plain(cursor: Cursor, format: SchemaFormat): Schema? {
        if (!FieldKind.Schema.accepts(cursor.node)) {
            cursor.report(DiagnosticCodes.FIELD_TYPE, "A schema must be an object or a boolean")
            return null
        }
        nested(cursor, format)
        val builder = SchemaBuilder()
        builder.format = format
        builder.location = cursor.location
        builder.definition = Values.of(cursor)
        val schema = builder.build()
        cursor.scope.elements.add(schema)
        return schema
    }

    private fun multiFormat(cursor: Cursor): Schema = cursor.read(Shapes.multiFormatSchema, SchemaBuilder()) { fields ->
        val written = fields.text(Keys.SCHEMA_FORMAT)
        schemaFormat = written
        written?.let { text -> format = formatOf(fields, text) }
        val body = fields.cursor(Keys.SCHEMA)
        body?.let { declared -> definition = Values.of(declared) }
        body?.takeIf { format in resolvable }?.let { declared -> nested(declared, format) }
    }

    private fun formatOf(fields: Fields, text: String): SchemaFormat {
        val format = SchemaFormats.of(text)
        if (format == SchemaFormat.Unknown) {
            val message = "The schema format ${shown(text)} is unknown to kapi, the schema is kept as it was written"
            fields.report(Keys.SCHEMA_FORMAT, DiagnosticCodes.SCHEMA_FORMAT_UNKNOWN, message)
        }
        return format
    }

    private fun nested(cursor: Cursor, format: SchemaFormat) {
        scanning(Scan(cursor = cursor, isNameMap = false, format = format))
    }

    private suspend fun DeepRecursiveScope<Scan, Unit>.scan(scan: Scan) {
        val key = scan.cursor.key
        if (!scan.isNameMap && key in scan.cursor.scope.scanned) return
        if (!scan.isNameMap) scan.cursor.scope.scanned[key] = Unit
        val entries = scan.cursor.named()
        val isReference = !scan.isNameMap && entries.any(References::isNested)
        if (isReference) {
            References.read(scan.cursor, ReferenceKind.Schema, scan.format)
            return
        }
        if (!scan.isNameMap) SchemaPatterns.check(entries)
        val schemas = entries.filterNot { entry -> !scan.isNameMap && isFree(entry.key) }
        schemas.forEach { entry ->
            callRecursive(scan.copy(cursor = entry.value, isNameMap = !scan.isNameMap && entry.key in names))
        }
        scan.cursor.items().forEach { item -> callRecursive(scan.copy(cursor = item, isNameMap = false)) }
    }

    private fun isFree(key: String): Boolean = key in data || key.startsWith(EXTENSION)

    private data class Scan(val cursor: Cursor, val isNameMap: Boolean, val format: SchemaFormat)
}
