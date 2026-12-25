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

package com.davils.kapi.spec.asyncapi

import com.davils.kapi.spec.asyncapi.model.binding.MessageBindings
import com.davils.kapi.spec.asyncapi.model.binding.MessageBindingsBuilder
import com.davils.kapi.spec.asyncapi.model.binding.OperationBindings
import com.davils.kapi.spec.asyncapi.model.binding.OperationBindingsBuilder
import com.davils.kapi.spec.asyncapi.model.info.ExternalDocs
import com.davils.kapi.spec.asyncapi.model.info.ExternalDocsBuilder
import com.davils.kapi.spec.asyncapi.model.message.CorrelationId
import com.davils.kapi.spec.asyncapi.model.message.CorrelationIdBuilder
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.asyncapi.model.message.MessageBuilder
import com.davils.kapi.spec.asyncapi.model.message.MessageTrait
import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kapi.spec.asyncapi.model.operation.OperationBuilder
import com.davils.kapi.spec.asyncapi.model.operation.OperationTrait
import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.asyncapi.model.schema.SchemaBuilder
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.value.Extensions
import com.davils.kapi.spec.core.value.Value
import com.davils.kore.core.annotation.DavilsInternal

internal class TraitMerge(private val document: Document, private val onCopy: (Int) -> Unit = {}) {
    private val values: ValueMerge = ValueMerge(isPlaced = true, onCopy = onCopy)

    fun operation(operation: Operation): Operation {
        val latest = operation.traits.mapNotNull { trait -> document.resolve(trait) }.asReversed()
        val builder = OperationBuilder()
        builder.location = operation.location
        builder.adopt(extensions(listOf(operation) + latest))
        builder.action = operation.action
        builder.channel = operation.channel
        builder.title = operation.title ?: latest.firstNotNullOfOrNull(OperationTrait::title)
        builder.summary = operation.summary ?: latest.firstNotNullOfOrNull(OperationTrait::summary)
        builder.description = operation.description ?: latest.firstNotNullOfOrNull(OperationTrait::description)
        builder.security.addAll(firstNonEmpty(listOf(operation.security) + latest.map(OperationTrait::security)))
        builder.tags.addAll(firstNonEmpty(listOf(operation.tags) + latest.map(OperationTrait::tags)))
        builder.externalDocs = merged(listOf(operation.externalDocs) + latest.map(OperationTrait::externalDocs), ::docs)
        builder.bindings = merged(listOf(operation.bindings) + latest.map(OperationTrait::bindings), ::bindings)
        builder.messages.addAll(operation.messages)
        builder.reply = operation.reply
        return builder.build()
    }

    fun message(message: Message): Message {
        val latest = message.traits.mapNotNull { trait -> document.resolve(trait) }.asReversed()
        val builder = MessageBuilder()
        builder.location = message.location
        builder.adopt(extensions(listOf(message) + latest))
        builder.headers = headers(message, latest)
        builder.payload = message.payload
        builder.correlationId = merged(listOf(message.correlationId) + latest.map(MessageTrait::correlationId), ::id)
        builder.contentType = message.contentType ?: latest.firstNotNullOfOrNull(MessageTrait::contentType)
        builder.name = message.name ?: latest.firstNotNullOfOrNull(MessageTrait::name)
        builder.title = message.title ?: latest.firstNotNullOfOrNull(MessageTrait::title)
        builder.summary = message.summary ?: latest.firstNotNullOfOrNull(MessageTrait::summary)
        builder.description = message.description ?: latest.firstNotNullOfOrNull(MessageTrait::description)
        builder.tags.addAll(firstNonEmpty(listOf(message.tags) + latest.map(MessageTrait::tags)))
        builder.externalDocs = merged(listOf(message.externalDocs) + latest.map(MessageTrait::externalDocs), ::docs)
        builder.bindings = merged(listOf(message.bindings) + latest.map(MessageTrait::bindings), ::bindings)
        builder.examples.addAll(firstNonEmpty(listOf(message.examples) + latest.map(MessageTrait::examples)))
        return builder.build()
    }

    private fun headers(message: Message, latest: List<MessageTrait>): Referable<Schema>? {
        val own = message.headers as? Referable.Inline<Schema>
        val merge = ValueMerge(isPlaced = own != null, onCopy = onCopy)
        val place = own?.run { value.location } ?: message.location
        return merged(listOf(message.headers) + latest.map(MessageTrait::headers)) { declared, inherited ->
            schema(merge, place, Both(declared, inherited))
        }
    }

    private fun schema(merge: ValueMerge, place: Location?, schemas: Both): Schema {
        val [own, inherited] = schemas
        val value = merge.merged(own = own.definition, inherited = inherited.definition)
        val isWhole = own.format != inherited.format || value === own.definition
        if (isWhole) return own
        val entries = (value as? Value.Mapping)?.entries.orEmpty()
        val builder = SchemaBuilder()
        builder.location = place
        builder.format = own.format
        builder.schemaFormat = own.schemaFormat
        builder.definition = Value.Mapping(entries = entries, location = place)
        return builder.build()
    }

    private fun docs(own: ExternalDocs, inherited: ExternalDocs): ExternalDocs {
        val builder = ExternalDocsBuilder()
        builder.location = own.location
        builder.adopt(extensions(listOf(own, inherited)))
        builder.description = own.description ?: inherited.description
        builder.url = own.url.ifEmpty { inherited.url }
        return builder.build()
    }

    private fun id(own: CorrelationId, inherited: CorrelationId): CorrelationId {
        val builder = CorrelationIdBuilder()
        builder.location = own.location
        builder.adopt(extensions(listOf(own, inherited)))
        builder.description = own.description ?: inherited.description
        builder.expression = own.expression.ifEmpty { inherited.expression }
        return builder.build()
    }

    private fun bindings(own: OperationBindings, inherited: OperationBindings): OperationBindings {
        val builder = OperationBindingsBuilder()
        builder.location = own.location
        builder.adopt(extensions(listOf(own, inherited)))
        builder.hasWebSocket = own.hasWebSocket || inherited.hasWebSocket
        builder.protocols.putAll(values.merged(own = own.protocols, inherited = inherited.protocols))
        return builder.build()
    }

    private fun bindings(own: MessageBindings, inherited: MessageBindings): MessageBindings {
        val builder = MessageBindingsBuilder()
        builder.location = own.location
        builder.adopt(extensions(listOf(own, inherited)))
        builder.hasWebSocket = own.hasWebSocket || inherited.hasWebSocket
        builder.protocols.putAll(values.merged(own = own.protocols, inherited = inherited.protocols))
        return builder.build()
    }

    private fun extensions(elements: List<Element>): Extensions {
        onCopy(elements.size - 1)
        val declared = elements.map { element -> element.extensions.entries }
        return Extensions(declared.reduce(values::merged))
    }

    private inline fun <reified T : Element> merged(latest: List<Referable<T>?>, combine: (T, T) -> T): Referable<T>? {
        val declared = latest.filterNotNull()
        val resolved = declared.mapNotNull { referable -> document.resolve(referable) }
        val isAlone = resolved.size < 2 || document.resolve(declared.first()) == null
        if (isAlone) return declared.firstOrNull()
        return Referable.Inline(resolved.reduce(combine))
    }

    private fun <T> firstNonEmpty(candidates: List<List<T>>): List<T> {
        val found = candidates.firstOrNull { candidate -> candidate.isNotEmpty() }.orEmpty()
        onCopy(found.size)
        return found
    }

    private data class Both(val own: Schema, val inherited: Schema)
}
