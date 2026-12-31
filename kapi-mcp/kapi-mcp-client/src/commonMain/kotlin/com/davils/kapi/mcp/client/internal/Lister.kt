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
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerDetails
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.protocol.core.json.ListPage
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import com.davils.kore.core.outcome.mapFailure
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private const val NAMELESS: String = "It has no name"

private const val TWICE: String = "The server offers it twice"

@OptIn(DavilsInternal::class)
internal class Lister(
    private val settings: ConnectionSettings,
    private val host: Host,
    private val asker: Asker,
    private val guard: Guard,
    private val events: Emitter<ConnectionEvent>,
) {
    suspend fun <D : Any> list(source: Source<D>): Outcome<Stock<D>, RemoteFailure> {
        val opened = host.opened().mapFailure(Setback::failure)
        return opened.flatMap { open -> listed(source, open.details) }
    }

    private suspend fun <D : Any> listed(source: Source<D>, details: ServerDetails): Outcome<Stock<D>, RemoteFailure> {
        if (!details.offers(source.kind)) {
            return Outcome.Success(Stock(entries = emptyMap(), blocked = emptySet(), until = null))
        }
        val answered = settings.timeSource.markNow()
        return pages(source).map { found ->
            val stock = stocked(source, details, found.entries)
            Stock(entries = stock.entries, blocked = stock.blocked, until = answered + found.timeToLive)
        }
    }

    private suspend fun pages(source: Source<*>): Outcome<Pages, RemoteFailure> {
        var pages: Outcome<Pages, RemoteFailure> = Outcome.Success(Pages())
        var left = settings.limits.maxPages
        while (left > 0 && isOpen(pages)) {
            left -= 1
            pages = pages.flatMap { found -> extended(source, found) }
        }
        return pages
    }

    private fun isOpen(pages: Outcome<Pages, RemoteFailure>): Boolean = pages is Outcome.Success && !pages.value.isDone

    private suspend fun extended(source: Source<*>, pages: Pages): Outcome<Pages, RemoteFailure> =
        page(source, pages.next).flatMap { page -> pages.with(page, settings.limits.maxEntries) }

    private suspend fun page(source: Source<*>, cursor: String?): Outcome<ListPage, RemoteFailure> {
        val params = buildJsonObject {
            cursor?.let { next -> put("cursor", JsonPrimitive(next)) }
        }
        val answer = asker.ask(Question(method = source.method, params = params, timeout = settings.timeout))
        return answer.flatMap { json -> Replies.read(json) { found -> ListPage.of(found, source.member) } }
    }

    private suspend fun <D : Any> stocked(
        source: Source<D>,
        details: ServerDetails,
        found: List<JsonObject>,
    ): Stocked<D> {
        val definitions = LinkedHashMap<String, JsonObject>()
        val entries = LinkedHashMap<String, D>()
        found.forEach { json ->
            when (val read = named(source = source, json = json, details = details, known = definitions.keys)) {
                is Outcome.Failure -> {
                    leaveOut(source = source, name = Replies.textIn(json, source.key).orEmpty(), reason = read.failure)
                }

                is Outcome.Success -> {
                    val [name, definition] = read.value
                    definitions[name] = json
                    entries[name] = definition
                }
            }
        }
        val blocked = guard.blocked(source.kind, definitions)
        return Stocked(entries - blocked, blocked)
    }

    private fun <D : Any> named(
        source: Source<D>,
        json: JsonObject,
        details: ServerDetails,
        known: Set<String>,
    ): Outcome<Pair<String, D>, String> {
        val name = Replies.textIn(json, source.key) ?: return Outcome.Failure(NAMELESS)
        val read = source.read(Found(name, json, details)).map { definition -> name to definition }
        return Outcome.Failure(TWICE).takeIf { name in known } ?: read
    }

    private fun leaveOut(source: Source<*>, name: String, reason: String) {
        events.emit {
            ConnectionEvent.LeftOut(server = settings.name, kind = source.kind, name = name, reason = reason)
        }
    }

    private data class Stocked<D : Any>(val entries: Map<String, D>, val blocked: Set<String>)
}
