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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.core.node.string
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal

internal class SwaggerReview(private val notes: UpgradeNotes, budget: WorkBudget) {
    private val fields: FieldReview = FieldReview(notes, budget)

    private val schemas: SchemaReview = SchemaReview(fields)

    private val sections: Map<String, (Located) -> YamlNode> = mapOf(
        Keys.PATHS to { place -> table(place, isKeyed = true, review = ::pathItem) },
        Keys.PARAMETERS to { place -> table(place, isKeyed = false, review = ::parameter) },
        Keys.RESPONSES to { place -> table(place, isKeyed = false, review = ::response) },
        SwaggerKeys.DEFINITIONS to { place -> table(place, isKeyed = false, review = schemas::reviewed) },
        SwaggerKeys.SECURITY_DEFINITIONS to { place -> table(place, isKeyed = false, review = ::security) },
    )

    private val operationFields: Map<String, (Located) -> YamlNode> = mapOf(
        Keys.PARAMETERS to ::parameters,
        Keys.RESPONSES to { place -> table(place, isKeyed = true, review = ::response) },
    )

    private val pathFields: Map<String, (Located) -> YamlNode> =
        SwaggerKeys.methods.associateWith<String, (Located) -> YamlNode> { ::operation } +
            mapOf<String, (Located) -> YamlNode>(Keys.PARAMETERS to ::parameters)

    private val valueFields: Map<String, (Located) -> YamlNode> = mapOf(
        Keys.SCHEMA to schemas::reviewed,
        Keys.ITEMS to schemas::reviewed,
        Keys.HEADERS to { place -> table(place, isKeyed = false, review = ::header) },
    )

    fun reviewed(root: YamlNode.Mapping): YamlNode =
        changed(fields.reviewed(Located(root, JsonPointer.ROOT), SwaggerShapes.document), sections)

    private fun pathItem(place: Located): YamlNode = changed(place, pathFields)

    private fun operation(place: Located): YamlNode =
        changed(fields.reviewed(place, SwaggerShapes.operation), operationFields)

    private fun parameters(place: Located): YamlNode {
        val sequence = place.node as? YamlNode.Sequence ?: return place.node
        return Trees.sequenceAt(sequence, Located.items(sequence, place.pointer).map(::parameter))
    }

    private fun parameter(place: Located): YamlNode {
        val shape = shapeOf(place.node) ?: return place.node
        val reviewed = fields.reviewed(place, shape)
        val isNameless = shape === SwaggerShapes.form && place.node[Keys.NAME] == null
        if (isNameless) notes.wrong(DiagnosticCodes.FIELD_MISSING, "A form field needs the field ${Keys.NAME}", place)
        return changed(reviewed, valueFields)
    }

    private fun shapeOf(parameter: YamlNode): SwaggerShape? {
        val isReference = ReferenceUpgrade.referenceOf(parameter) != null
        val placed = parameter[Keys.IN].string()?.let(SwaggerShapes.placed::get)
        val named = SwaggerShapes.contentType.takeIf { SwaggerKeys.isContentType(parameter) }
        return (placed ?: named ?: SwaggerShapes.parameter).takeUnless { isReference }
    }

    private fun response(place: Located): YamlNode = valued(place, SwaggerShapes.response)

    private fun header(place: Located): YamlNode = valued(place, SwaggerShapes.header)

    private fun valued(place: Located, shape: SwaggerShape): YamlNode {
        if (ReferenceUpgrade.referenceOf(place.node) != null) return place.node
        return changed(fields.reviewed(place, shape), valueFields)
    }

    private fun security(place: Located): YamlNode {
        val shape = place.node[Keys.TYPE].string()?.let(SwaggerShapes.schemes::get)
        return shape?.let { known -> fields.reviewed(place, known).node } ?: place.node
    }

    private fun table(place: Located, isKeyed: Boolean, review: (Located) -> YamlNode): YamlNode {
        val change: (String, YamlNode) -> YamlNode = { name, node -> review(Located(node, place.pointer.child(name))) }
        if (isKeyed) return Trees.keyed(place.node, change)
        return Trees.mapped(place.node, change)
    }

    private fun changed(place: Located, changes: Map<String, (Located) -> YamlNode>): YamlNode {
        val mapping = place.node as? YamlNode.Mapping ?: return place.node
        return Trees.mappingAt(mapping, mapping.entries.map { entry -> changedEntry(entry, place, changes) })
    }

    private fun changedEntry(
        entry: YamlEntry,
        place: Located,
        changes: Map<String, (Located) -> YamlNode>,
    ): YamlEntry {
        val key = Trees.keyOf(entry)
        val change = key?.let(changes::get) ?: return entry
        return YamlEntry(key = entry.key, value = change(Located(entry.value, place.pointer.child(key))))
    }
}
