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
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.read.shape.FieldKind
import com.davils.kapi.spec.openapi.read.shape.Suggestions
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class FieldReview(private val notes: UpgradeNotes, private val budget: WorkBudget) {
    fun reviewed(place: Located, shape: SwaggerShape): Located {
        val mapping = place.node as? YamlNode.Mapping ?: return place
        budget.spend(1L + mapping.entries.size)
        val entries = mapping.entries.mapNotNull { entry -> entryOf(entry, place, shape) }
        return Located(Trees.mappingAt(mapping, entries), place.pointer)
    }

    private fun entryOf(entry: YamlEntry, place: Located, shape: SwaggerShape): YamlEntry? {
        val key = Trees.keyOf(entry) ?: return entry
        val value = Located(entry.value, place.pointer.child(key))
        val isUnknown = shape.isUnknown(key)
        if (isUnknown) reportUnknown(key, value.copy(node = entry.key), shape)
        val reviewed = value.takeUnless { isUnknown }?.let { known -> valueOf(key, known, shape) }
        return reviewed?.let { node -> YamlEntry(key = entry.key, value = node) }
    }

    private fun valueOf(key: String, value: Located, shape: SwaggerShape): YamlNode? {
        if (shape.isList(key)) return listed(key, value, shape)
        return typed(key, value, shape)
    }

    private fun reportUnknown(key: String, place: Located, shape: SwaggerShape) {
        val nearest = Suggestions.nearest(key, shape.known)
        val hint = nearest?.let { name -> ", did you mean $name?" }
        val message = "$key is no field of ${shape.subject} in Swagger ${SwaggerKeys.VERSION}" + hint.orEmpty()
        notes.wrong(DiagnosticCodes.FIELD_UNKNOWN, message, place)
    }

    private fun typed(key: String, value: Located, shape: SwaggerShape): YamlNode? {
        val kind = shape.kindOf(key)
        val isAccepted = kind == null || kind.accepts(value.node)
        if (!isAccepted) mistyped("$key of ${shape.subject}", value, kind)
        return value.node.takeIf { isAccepted }
    }

    private fun listed(key: String, value: Located, shape: SwaggerShape): YamlNode? {
        val name = "$key of ${shape.subject}"
        val sequence = value.node as? YamlNode.Sequence
        if (sequence == null) mistyped(name, value, FieldKind.Sequence)
        val seen = OrderedSet<String>()
        val items = Located.items(sequence, value.pointer).filter { item -> isDistinct(name, item, seen) }
        return sequence?.let { origin -> Trees.sequenceAt(origin, items.map(Located::node)) }
    }

    private fun isDistinct(name: String, item: Located, seen: OrderedSet<String>): Boolean {
        val text = (item.node as? YamlNode.Scalar)?.takeIf(FieldKind.Text::accepts)?.value
        if (text == null) mistyped("A value of $name", item, FieldKind.Text)
        val isNew = text != null && seen.add(text)
        if (text != null && !isNew) notes.wrong(DiagnosticCodes.FIELD_DUPLICATE, "$name repeats '$text'", item)
        return isNew
    }

    private fun mistyped(name: String, place: Located, kind: FieldKind) {
        notes.wrong(DiagnosticCodes.FIELD_TYPE, "$name must be ${kind.label}", place)
    }
}
