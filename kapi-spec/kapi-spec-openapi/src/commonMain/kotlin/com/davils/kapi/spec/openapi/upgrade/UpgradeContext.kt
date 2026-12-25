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

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.core.node.string
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal

private const val LOCAL_PATHS: String = "#/${Keys.PATHS}/"
private val bodyPlacements: Set<String> = setOf(SwaggerKeys.BODY, SwaggerKeys.FORM_DATA)

internal class UpgradeContext(
    private val root: YamlNode,
    val notes: UpgradeNotes,
    val budget: WorkBudget,
    private val moved: (JsonPointer, List<Int?>) -> Unit,
) {
    val consumes: List<String> = Trees.texts(root[SwaggerKeys.CONSUMES]) ?: listOf(SwaggerKeys.JSON)

    val produces: List<String> = Trees.texts(root[SwaggerKeys.PRODUCES]) ?: listOf(SwaggerKeys.JSON)

    val servers: Servers = Servers(
        host = root[SwaggerKeys.HOST].string(),
        basePath = root[SwaggerKeys.BASE_PATH].string(),
        budget = budget,
    )

    val schemas: SchemaUpgrade = SchemaUpgrade(budget)

    private val styles: CollectionStyles = CollectionStyles(notes)

    private val simple: SimpleSchemaUpgrade = SimpleSchemaUpgrade(styles, schemas)

    val parameters: ParameterUpgrade = ParameterUpgrade(simple, styles)

    val bodies: BodyUpgrade = BodyUpgrade(
        schemas = schemas,
        simple = simple,
        styles = styles,
        budget = budget,
    )

    val responses: ResponseUpgrade = ResponseUpgrade(
        schemas = schemas,
        simple = simple,
        styles = styles,
        budget = budget,
    )

    private val shared: Map<String, YamlNode> = sharedOf(root[Keys.PARAMETERS])

    private val sharedResponses: Map<String, YamlNode> = sharedOf(root[Keys.RESPONSES])

    fun resolved(parameter: YamlNode): YamlNode {
        val reference = ReferenceUpgrade.referenceOf(parameter) ?: return parameter
        val name = ReferenceUpgrade.localName(reference = reference, section = Keys.PARAMETERS)
        return name?.let(shared::get) ?: positioned(reference) ?: parameter
    }

    private fun positioned(reference: String): YamlNode? {
        val local = reference.takeIf { text -> text.startsWith(LOCAL_PATHS) }?.let(UriResolution::parse)
        val pointer = local?.let(UriResolution::pointerOf)?.takeIf { place -> Relocations.listEnd(place) != null }
        return pointer?.let(root::at)
    }

    fun responseOf(reference: String): Located? {
        val name = ReferenceUpgrade.localName(reference = reference, section = Keys.RESPONSES)
        val response = name?.let(sharedResponses::get)
        return response?.let { node -> Located(node, JsonPointer.of(Keys.RESPONSES, name)) }
    }

    fun parametersOf(node: YamlNode, place: JsonPointer, kept: List<Located>): YamlNode {
        val sequence = node as? YamlNode.Sequence ?: return node
        val declared = Located.items(sequence, place)
        if (kept.size < declared.size) {
            val positions = KeyedMap<String, Int>()
            kept.forEachIndexed { index, parameter -> positions[parameter.pointer.text] = index }
            moved(place, declared.map { parameter -> positions[parameter.pointer.text] })
        }
        return Trees.sequenceOf(kept.map(parameters::upgraded))
    }

    fun isBody(parameter: YamlNode): Boolean = resolved(parameter)[Keys.IN].string() in bodyPlacements

    private fun sharedOf(node: YamlNode?): Map<String, YamlNode> {
        val named = Trees.entriesOf(node).mapNotNull { entry ->
            Trees.keyOf(entry)?.let { name -> name to entry.value }
        }
        return named.toKeyedMap()
    }
}
