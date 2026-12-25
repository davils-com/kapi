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

package com.davils.kapi.spec.asyncapi.read.reference

import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.diagnostic.shown
import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.asyncapi.model.schema.SchemaFormat
import com.davils.kapi.spec.asyncapi.read.Cursor
import com.davils.kapi.spec.asyncapi.read.ReadScope
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.load.DocumentLoader
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Target
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val COMPONENT_DEPTH: Int = 3

private val schemas: List<String> = listOf("components", "schemas")

internal class TargetResolver(
    private val scope: ReadScope,
    private val loader: DocumentLoader,
    private val root: DocumentUri,
) {
    private val targets: MutableMap<Target, Element> = KeyedMap()

    private val aliases: MutableMap<Target, Target> = KeyedMap()

    private val requests: MutableMap<Target, PendingReference> = KeyedMap()

    suspend fun resolve(): Map<Target, Element> {
        var pending = scope.references.next()
        while (pending != null) {
            currentCoroutineContext().ensureActive()
            follow(pending)
            pending = scope.references.next()
        }
        return targets + aliased()
    }

    private suspend fun follow(pending: PendingReference) {
        val target = pending.reference.target
        val first = requests[target]
        if (first == null) {
            val request = pending.copy(format = declaredFormat(target) ?: pending.format)
            requests[target] = request
            load(request)
            return format(request, pending)
        }
        if (first.kind == pending.kind) return format(first, pending)
        val text = pending.reference.text
        val message = "${shown(text)} is read as ${first.kind.label} elsewhere and as ${pending.kind.label} here"
        pending.from.report(DiagnosticCodes.REFERENCE_KIND, message)
    }

    private fun declaredFormat(target: Target): SchemaFormat? {
        val tokens = target.pointer.tokens
        val isComponent = tokens.size == COMPONENT_DEPTH && tokens.take(2) == schemas
        return SchemaFormat.AsyncApi.takeIf { isComponent && target.document == root }
    }

    private fun format(first: PendingReference, pending: PendingReference) {
        val read = targets[first.reference.target] as? Schema
        val isOwn = read?.schemaFormat != null
        val formats = setOf(first.format, pending.format)
        val isMixed = formats.size > 1 && SchemaFormat.OpenApi in formats
        if (isOwn || !isMixed) return
        val message = "${shown(pending.reference.text)} is read as a schema of the format ${first.format} elsewhere, " +
            "but the schema here has the format ${pending.format}"
        pending.from.report(DiagnosticCodes.SCHEMA_FORMAT_MIXED, message)
    }

    private suspend fun load(pending: PendingReference) {
        val target = pending.reference.target
        val document = loader.load(target.document, pending.from.location) ?: return
        val node = document.root.at(target.pointer)
        if (node == null) {
            val message = "${shown(pending.reference.text)} points at nothing in ${target.document}"
            return pending.from.report(DiagnosticCodes.REFERENCE_UNRESOLVED, message)
        }
        val cursor = Cursor(scope = scope, document = document, place = Place.of(target.pointer), node = node)
        keep(target, TargetReaders.read(pending.kind, cursor, pending.format))
    }

    private fun keep(target: Target, read: Referable<Element>?) {
        when (read) {
            is Referable.Inline -> targets[target] = read.value
            is Referable.Referenced -> aliases[target] = read.reference.target
            null -> Unit
        }
    }

    private fun aliased(): Map<Target, Element> {
        val resolved = aliases.keys.mapNotNull { start -> end(start)?.let { element -> start to element } }
        return resolved.toKeyedMap()
    }

    private fun end(start: Target): Element? {
        val limit = scope.configuration.limits.maximumReferenceHops
        val chain = generateSequence(start) { target -> aliases[target] }
        val hops = chain.take(limit + 1).toList()
        if (hops.size > limit) {
            chained(start, hops)
            return null
        }
        return targets[hops.last()]
    }

    private fun chained(start: Target, hops: List<Target>) {
        val from = requests.getValue(start).from
        if (OrderedSet(hops).size < hops.size) {
            return from.report(DiagnosticCodes.REFERENCE_CYCLE, "The reference leads back to itself")
        }
        val message = "The reference passes through more references than a reading follows"
        from.report(DiagnosticCodes.REFERENCE_CHAIN_TOO_LONG, message)
    }
}
