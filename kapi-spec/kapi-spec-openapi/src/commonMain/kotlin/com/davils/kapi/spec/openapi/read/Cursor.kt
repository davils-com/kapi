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

package com.davils.kapi.spec.openapi.read

import com.davils.kaml.core.model.YamlTag
import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.boolean
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.read.reference.SchemaBase
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.ViolationCode

internal class Cursor(
    val scope: ReadScope,
    val document: LoadedDocument,
    val place: Place,
    val node: YamlNode,
    val base: SchemaBase? = null,
) {
    val location: Location get() = document.locate(place, node.range)

    val isMapping: Boolean get() = node is YamlNode.Mapping

    val scalar: YamlNode.Scalar? get() = node as? YamlNode.Scalar

    val text: String? get() = scalar?.takeIf { it.tag == YamlTag.STRING }?.value

    fun flag(): Boolean? = node.boolean()

    fun child(token: String, node: YamlNode): Cursor {
        val length = (node as? YamlNode.Scalar)?.run { value.length } ?: 0
        scope.budget.spendText(length)
        return Cursor(
            scope = scope,
            document = document,
            place = place.child(token),
            node = node,
            base = base,
        )
    }

    fun with(node: YamlNode): Cursor = Cursor(
        scope = scope,
        document = document,
        place = place,
        node = node,
        base = base,
    )

    fun within(base: SchemaBase): Cursor = Cursor(
        scope = scope,
        document = document,
        place = place,
        node = node,
        base = base,
    )

    fun items(): List<Cursor> {
        val sequence = node as? YamlNode.Sequence ?: return emptyList()
        return sequence.items.mapIndexed { index, item -> child(index.toString(), item) }
    }

    fun texts(subject: String): List<String> {
        if (node !is YamlNode.Sequence) report(DiagnosticCodes.FIELD_TYPE, "The $subject must be an array")
        return items().mapNotNull { item -> item.textIn(subject) }
    }

    fun entries(): List<Entry> {
        val mapping = node as? YamlNode.Mapping ?: return emptyList()
        return mapping.entries.mapNotNull(::entryOf)
    }

    fun named(): List<Entry> {
        val [merged, named] = entries().partition(Entry::isMergeKey)
        merged.forEach(Entry::refuseMerge)
        return named
    }

    fun report(code: ViolationCode, message: String) {
        scope.report(code = code, message = message, location = location, snippet = document.snippet(location))
    }

    private fun textIn(subject: String): String? {
        val value = text
        if (value == null) report(DiagnosticCodes.FIELD_TYPE, "A value of the $subject must be a string")
        return value
    }

    private fun entryOf(entry: YamlEntry): Entry? {
        val key = (entry.key as? YamlNode.Scalar)?.value
        if (key == null) {
            val location = document.locate(place, entry.key.range)
            val code = DiagnosticCodes.SOURCE_KEY_NOT_SCALAR
            val message = "A key must be a scalar"
            scope.report(code = code, message = message, location = location, snippet = document.snippet(location))
        }
        return key?.let { name -> Entry(name, entry.key, child(name, entry.value)) }
    }
}
