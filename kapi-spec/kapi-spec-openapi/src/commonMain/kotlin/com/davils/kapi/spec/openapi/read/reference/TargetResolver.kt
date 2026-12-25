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

package com.davils.kapi.spec.openapi.read.reference

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.load.DocumentLoader
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.read.Cursor
import com.davils.kapi.spec.openapi.read.ReadScope
import com.davils.kapi.spec.openapi.upgrade.Relocations
import com.davils.kapi.spec.openapi.upgrade.SchemaUpgrade
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class TargetResolver(
    private val scope: ReadScope,
    private val loader: DocumentLoader,
    private val relocations: Relocations,
) {
    private val parts: SchemaUpgrade = SchemaUpgrade(scope.budget) { reference -> reference }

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
            requests[target] = pending
            return load(pending)
        }
        if (first.kind == pending.kind) return
        val text = pending.reference.text
        val message = "'$text' is read as ${first.kind.label} elsewhere and as ${pending.kind.label} here"
        pending.from.report(DiagnosticCodes.REFERENCE_KIND, message)
    }

    private suspend fun load(pending: PendingReference) {
        val target = pending.reference.target
        val document = loader.load(target.document, pending.from.location)
        val pointer = relocations.placeOf(target)
        val node = pointer?.let { place -> nodeAt(document, place) }
        if (document != null && node == null) {
            val message = "'${pending.reference.text}' points at nothing in ${target.document}"
            pending.from.report(DiagnosticCodes.REFERENCE_UNRESOLVED, message)
        }
        if (document == null || pointer == null || node == null) return
        val root = Cursor(scope = scope, document = document, place = Place.ROOT, node = document.root)
        SelfBase.adopt(root)
        val cursor = Cursor(scope = scope, document = document, place = Place.of(pointer), node = node)
        val schema = pending.takeIf { it.kind == ReferenceKind.Schema }?.let { schemaAt(root, pointer, pending) }
        keep(target, TargetReaders.read(pending.kind, schema ?: cursor))
    }

    private fun nodeAt(document: LoadedDocument?, place: JsonPointer): YamlNode? = document?.run { root.at(place) }

    private fun schemaAt(root: Cursor, pointer: JsonPointer, pending: PendingReference): Cursor? {
        val cursor = SchemaBases.descended(root, pointer) ?: return null
        val document = root.document
        val isPart = relocations.isPart(document.uri, document.root, pending.from.document.uri)
        return cursor.takeUnless { isPart } ?: cursor.with(parts.upgraded(cursor.node))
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
