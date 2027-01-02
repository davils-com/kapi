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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.event.StoreKind
import com.davils.kapi.mcp.client.pin.DefinitionChange
import com.davils.kapi.mcp.client.pin.DefinitionReview
import com.davils.kapi.mcp.client.pin.Pin
import com.davils.kapi.mcp.client.pin.PinBook
import com.davils.kapi.mcp.client.pin.PinTrust
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val INSTRUCTIONS: String = "instructions"

private const val SPARE: Int = 4

private val EMPTY: PinBook = PinBook(seen = emptySet(), pins = emptyList())

internal class Guard(
    private val settings: ConnectionSettings,
    private val fingerprints: Fingerprints,
    private val events: Emitter<ConnectionEvent>,
) {
    private val pins = settings.pins

    private val turn: Mutex = Mutex()

    private val declined: LinkedHashSet<String> = LinkedHashSet()

    private val mostDeclined: Int = settings.limits.maxEntries * DefinitionKind.entries.size

    private val mostTrusted: Int = settings.limits.maxEntries * SPARE

    private var unsaved: PinBook? = null

    suspend fun instructions(text: String): String? {
        val definition = JsonObject(mapOf(INSTRUCTIONS to JsonPrimitive(text)))
        val blocked = blocked(DefinitionKind.Instructions, mapOf(INSTRUCTIONS to definition))
        return text.takeIf { blocked.isEmpty() }
    }

    suspend fun blocked(kind: DefinitionKind, definitions: Map<String, JsonObject>): Set<String> {
        val isHeld = pins.trust != PinTrust.Everything && kind in pins.kinds
        if (!isHeld) return emptySet()
        return turn.withLock { held(kind, definitions) }
    }

    suspend fun forgetRefusals() {
        turn.withLock { declined.clear() }
    }

    private suspend fun held(kind: DefinitionKind, definitions: Map<String, JsonObject>): Set<String> {
        val loaded = attempted { pins.store.load(settings.name) }
        loaded.exceptionOrNull()?.let(::storeFailed)
        val book = unsaved ?: loaded.getOrNull() ?: EMPTY
        val changes = changesOf(kind, definitions, book)
        val trusted = changes.takeIf { loaded.isSuccess }.orEmpty().filter { change -> isTrusted(change, book) }
        val approved = trusted + reviewed(changes - trusted.toSet())
        val isChanged = approved.isNotEmpty() || kind !in book.seen || unsaved != null
        if (loaded.isSuccess && isChanged) keep(kind, book, approved)
        val refused = changes - approved.toSet()
        refused.forEach(::block)
        return refused.map { change -> change.offered.name }.toSet()
    }

    private suspend fun changesOf(
        kind: DefinitionKind,
        definitions: Map<String, JsonObject>,
        book: PinBook,
    ): List<DefinitionChange> {
        val known = book.pins.filter { pin -> pin.kind == kind }.associateBy(Pin::name)
        val offered = definitions.map { [name, definition] ->
            Pin(
                kind = kind,
                name = name,
                fingerprint = fingerprints.of(definition, pins.ignoredMembers),
                definition = definition,
            )
        }
        val changed = offered.filter { pin -> known[pin.name]?.fingerprint != pin.fingerprint }
        return changed.map { pin -> DefinitionChange(offered = pin, approved = known[pin.name]) }
    }

    private fun isTrusted(change: DefinitionChange, book: PinBook): Boolean {
        val kind = change.offered.kind
        val needed = PinTrust.Additions.takeIf { kind in book.seen } ?: PinTrust.FirstUse
        val isRoomLeft = book.pins.count { pin -> pin.kind == kind } < mostTrusted
        return isRoomLeft && change.approved == null && pins.trust >= needed
    }

    private suspend fun reviewed(changes: List<DefinitionChange>): List<DefinitionChange> {
        val open = changes.filter { change -> keyOf(change) !in declined }
        val reviewer = pins.reviewer?.takeIf { open.isNotEmpty() } ?: return emptyList()
        val answer = attempted { reviewer.review(DefinitionReview(settings.name, open)) }
        val approved = open.filter { change -> change in answer.getOrNull().orEmpty() }
        if (answer.isSuccess) decline(open - approved.toSet())
        return approved
    }

    private fun decline(changes: List<DefinitionChange>) {
        declined += changes.map(::keyOf)
        declined -= declined.take((declined.size - mostDeclined).coerceAtLeast(0)).toSet()
    }

    private suspend fun keep(kind: DefinitionKind, book: PinBook, approved: List<DefinitionChange>) {
        val added = approved.map(DefinitionChange::offered)
        val names = added.map(Pin::name).toSet()
        val kept = book.pins.filterNot { pin -> pin.kind == kind && pin.name in names }
        val next = PinBook(book.seen + kind, kept + added)
        val saved = attempted { pins.store.save(settings.name, next) }
        unsaved = next.takeIf { saved.isFailure }
        saved.exceptionOrNull()?.let(::storeFailed)
    }

    private fun keyOf(change: DefinitionChange): String =
        listOf(change.offered.kind.name, change.offered.fingerprint, change.offered.name).joinToString(" ")

    private fun block(change: DefinitionChange) {
        events.emit {
            ConnectionEvent.Blocked(
                server = settings.name,
                kind = change.offered.kind,
                name = change.offered.name,
                isNew = change.approved == null,
            )
        }
    }

    private fun storeFailed(failure: Throwable) {
        events.emit { ConnectionEvent.StoreFailed(settings.name, StoreKind.Pins, FailureTypes.of(failure)) }
    }
}
