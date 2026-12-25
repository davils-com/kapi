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

package com.davils.kapi.spec.core.load

import com.davils.kaml.core.model.YamlTag
import com.davils.kaml.core.node.YamlNode
import com.davils.kapi.spec.core.diagnostic.Findings
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.violation.ViolationCode

/**
 * Finds keys of one mapping that differ in YAML but have the same text, such as the number `200` and the string
 * `'200'`. JSON knows only the text, so a reader would keep one of the two and drop the other.
 *
 * @param findings the findings of the reading.
 * @param code the code to report with.
 * @since 2.1.0
 */
@DavilsInternal
public class RepeatedKeys(private val findings: Findings, private val code: ViolationCode) {
    /**
     * Reports every key of [document] whose text an earlier key of the same mapping has.
     *
     * @param document the document.
     * @since 2.1.0
     */
    public fun review(document: LoadedDocument) {
        val pending = ArrayDeque(listOf(Place.ROOT to document.root))
        while (pending.isNotEmpty()) {
            val [place, node] = pending.removeLast()
            (node as? YamlNode.Mapping)?.let { mapping -> review(document, place, mapping) }
            pending += childrenOf(place, node)
        }
    }

    private fun review(document: LoadedDocument, place: Place, mapping: YamlNode.Mapping) {
        val keys = mapping.entries.mapNotNull { entry -> entry.key as? YamlNode.Scalar }
        val isDistinct = keys.all { key -> key.tag == YamlTag.STRING }
        if (isDistinct) return
        val seen = HashSet<String>()
        val repeated = keys.filterNot { key -> seen.add(key.value) }
        repeated.forEach { key ->
            val location = document.locate(place.child(key.value), key.range)
            val message = "The key ${SafeText.quoted(key.value)} appears more than once with different types"
            findings.report(code = code, message = message, location = location, snippet = document.snippet(location))
        }
    }

    private fun childrenOf(place: Place, node: YamlNode): List<Pair<Place, YamlNode>> = when (node) {
        is YamlNode.Scalar -> {
            emptyList()
        }

        is YamlNode.Sequence -> {
            node.items.mapIndexed { index, item -> place.child(index.toString()) to item }
        }

        is YamlNode.Mapping -> {
            node.entries.map { entry -> place.child((entry.key as? YamlNode.Scalar)?.value.orEmpty()) to entry.value }
        }
    }
}
