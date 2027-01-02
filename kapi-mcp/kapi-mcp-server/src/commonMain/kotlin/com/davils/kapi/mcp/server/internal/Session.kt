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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.call.Identities
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kapi.mcp.protocol.server.ClientLine
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kapi.mcp.protocol.server.Introduction
import com.davils.kapi.mcp.server.endpoint.EndpointSettings
import com.davils.kapi.mcp.server.endpoint.SessionLimits
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.principal.Principal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class Session(
    val id: String,
    private val owner: Principal?,
    private val methods: Methods,
    introduction: Introduction,
    settings: EndpointSettings,
    private val timeSource: TimeSource.WithComparableMarks,
) {
    private val limits: SessionLimits = settings.sessions

    private val longest: Duration = Duration.INFINITE.takeIf { owner == null } ?: limits.maxListening

    private val lock = Mutex()

    private val running = mutableMapOf<JsonPrimitive, Run>()

    private val finished = ArrayDeque<EventStream>()

    private val pushed = EventStream(number = 0, maxEvents = limits.maxEvents)

    private val listener = MutableStateFlow(0)

    private val listeners = MutableStateFlow(0)

    private val used = AtomicReference(timeSource.markNow())

    private var opened: Int = 0

    private val watch: SessionWatch? = methods.subscriptions?.watch(settings.context, pushed::append)

    private val volume: Volume? = methods.volume()

    private val conversation = Conversation(
        introduction = introduction,
        service = ::serve,
        outlet = ::deliver,
        context = settings.context,
    )

    val version: String? get() = conversation.version

    suspend fun open() {
        conversation.open()
    }

    fun isOwnedBy(principal: Principal?): Boolean = Identities.of(owner) == Identities.of(principal)

    fun touch() {
        used.store(timeSource.markNow())
    }

    suspend fun isExpired(): Boolean = lock.withLock {
        val isQuiet = running.isEmpty() && listeners.value == 0
        isQuiet && used.load().elapsedNow() > limits.maxIdle
    }

    suspend fun ask(message: Message.Request, flight: Flight): Outcome<EventStream, Refusal> {
        val begun = lock.withLock { begun(message, flight) }
        if (begun is Outcome.Success) conversation.receive(message)
        return begun
    }

    suspend fun tell(message: Message) {
        conversation.receive(message)
        ParamsReader.cancelledBy(message)?.let { id -> finish(id) }
    }

    fun listen(position: Int = pushed.position): Flow<Outgoing> {
        val own = listener.updateAndGet { newest -> newest + 1 }
        return heard(own, position)
    }

    private fun heard(own: Int, position: Int): Flow<Outgoing> = flow {
        val pushes = pushed.after(position).onCompletion { cause -> if (cause == null) emit(ENDED) }
        val replaced = listener.filter { newest -> newest != own }.map { ENDED }
        val expired = flow {
            delay(longest)
            emit(ENDED)
        }
        listeners.update { count -> count + 1 }
        try {
            emitAll(merge(pushes, replaced, expired).takeWhile { message -> message !== ENDED })
        } finally {
            left()
        }
    }

    suspend fun placeOf(eventId: String): Place? {
        val [number, position] = EventIds.read(eventId) ?: return null
        val stream = lock.withLock { streamOf(number) }
        return stream?.takeIf { found -> found.isKept(position) }?.let { found -> Place(found, position) }
    }

    fun from(place: Place): Flow<Outgoing> {
        if (place.stream === pushed) return listen(place.position)
        return place.stream.after(place.position)
    }

    suspend fun close() {
        watch?.close()
        pushed.end()
        conversation.close()
        lock.withLock {
            running.values.forEach { run -> run.stream.end() }
            running.clear()
            finished.clear()
        }
    }

    private fun begun(message: Message.Request, flight: Flight): Outcome<EventStream, Refusal> {
        val refusal = REPEATED.takeIf { message.id in running } ?: BUSY.takeIf { running.size >= limits.maxRequests }
        if (refusal != null) return Outcome.Failure(refusal)
        opened += 1
        val created = EventStream(number = opened, maxEvents = limits.maxEvents)
        running[message.id] = Run(flight, created)
        return Outcome.Success(created)
    }

    private fun left() {
        listeners.update { count -> count - 1 }
        touch()
    }

    private fun streamOf(number: Int): EventStream? =
        (running.values.map(Run::stream) + finished + pushed).firstOrNull { stream -> stream.number == number }

    private suspend fun serve(request: Message.Request, client: ClientLine): Outcome<JsonObject, ProtocolFailure> {
        val run = lock.withLock { running[request.id] }
        return run?.let { found -> methods.serve(request, client, found.flight.copy(watch = watch, volume = volume)) }
            ?: Outcome.Failure(ProtocolFailure.INTERNAL)
    }

    private suspend fun deliver(message: Message, relatedTo: JsonPrimitive?) {
        if (relatedTo == null) return pushed.append(message)
        val stream = lock.withLock { running[relatedTo]?.stream }
        stream?.append(message)
        if (message is Message.Answer) finish(relatedTo)
    }

    private suspend fun finish(id: JsonPrimitive) {
        lock.withLock {
            val run = running.remove(id) ?: return
            run.stream.end()
            if (run.stream.length > 0) finished += run.stream
            while (finished.sumOf(EventStream::length) > limits.maxReplayLength) finished.removeFirst()
        }
        touch()
    }

    data class Place(val stream: EventStream, val position: Int)

    private data class Run(val flight: Flight, val stream: EventStream)

    private companion object {
        val ENDED: Outgoing = Outgoing(text = "")

        val REPEATED: Refusal = Refusal.request("A request with this id runs already")

        val BUSY: Refusal = Refusal.request(
            message = "The session has too many open requests",
            status = HttpStatus.SERVICE_UNAVAILABLE,
            headers = listOf("Retry-After" to "60"),
        )
    }
}
