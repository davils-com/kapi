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

package com.davils.kapi.spec.asyncapi.structure

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.string
import com.davils.kaml.core.node.withEntries
import com.davils.kaml.core.node.yamlScalar
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.model.binding.ChannelBindings
import com.davils.kapi.spec.asyncapi.model.binding.MessageBindings
import com.davils.kapi.spec.asyncapi.model.binding.OperationBindings
import com.davils.kapi.spec.asyncapi.model.binding.ServerBindings
import com.davils.kapi.spec.asyncapi.model.message.MessageExample
import com.davils.kapi.spec.asyncapi.model.security.OAuthFlows
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.PointerTree
import com.davils.kapi.spec.core.model.Element
import com.davils.kore.core.annotation.DavilsInternal

private const val PULSAR: String = "pulsar"

private const val IBM_MQ: String = "ibmmq"

private const val TYPE: String = "type"

private const val HEADERS: String = "headers"

private val unknown: Set<String> = setOf("mqtt5", "mercure")

private val typed: YamlEntry = YamlEntry(key = yamlScalar(TYPE), value = yamlScalar("string"))

internal class SchemaGaps(private val document: DocumentUri, model: Document) {
    private val elements: List<Element> = model.walk().toList()

    private val forgotten: PointerTree = PointerTree(
        placesOf<ServerBindings>(unknown) +
            placesOf<ChannelBindings>(unknown) +
            placesOf<OperationBindings>(unknown + PULSAR) +
            placesOf<MessageBindings>(unknown + PULSAR) +
            extensionsOf<MessageExample>() +
            extensionsOf<OAuthFlows>(),
    )

    private val ambiguous: PointerTree = PointerTree(placesOf<MessageBindings>(setOf(IBM_MQ)))

    fun closed(root: YamlNode): YamlNode {
        val known = forgotten.changed(root) { null }
        return ambiguous.changed(known, ::withType)
    }

    private fun withType(binding: YamlNode): YamlNode {
        val mapping = binding as? YamlNode.Mapping ?: return binding
        val isClear = mapping.entries.any { entry -> entry.key.string() == TYPE || entry.key.string() == HEADERS }
        return mapping.takeIf { isClear } ?: mapping.withEntries(mapping.entries + typed)
    }

    private inline fun <reified T : Element> placesOf(names: Set<String>): List<JsonPointer> =
        located<T>().flatMap { [pointer, _] -> names.map(pointer::child) }

    private inline fun <reified T : Element> extensionsOf(): List<JsonPointer> = located<T>().flatMap { located ->
        val [pointer, element] = located
        element.extensions.names.map { name -> pointer.child("$name") }
    }

    private inline fun <reified T : Element> located(): List<Pair<JsonPointer, Element>> {
        val found = elements.filterIsInstance<T>()
        val inRoot = found.filter { element -> element.location?.document == document }
        return inRoot.mapNotNull { element -> element.location?.let { location -> location.pointer to element } }
    }
}
