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

package com.davils.kapi.runtime.client.stream

import com.davils.kapi.runtime.client.ClientEvent
import com.davils.kapi.runtime.client.ClientSettingsBuilder
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.Note
import com.davils.kapi.runtime.client.fixture.RecordingLogger
import com.davils.kapi.runtime.client.fixture.collecting
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.core.framing.FramingFailure
import com.davils.kapi.runtime.core.framing.ServerSentEvent
import com.davils.kapi.runtime.core.framing.framingLimits
import com.davils.kollect.core.meterRegistry
import com.davils.konfetti.core.eventBus
import com.davils.kontinuity.core.CallRejectedException
import com.davils.kontinuity.core.InstanceName
import com.davils.kontinuity.core.ResilienceKind
import com.davils.kontinuity.core.Stage
import com.davils.kontinuity.policy.resilience
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.kheck.Logger
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val LINE: String = "\n"

private const val CONTROL: Char = '\u0001'

private const val NOTE: String = """{"text":"a"}"""

private const val LAST_EVENT_ID: String = "Last-Event-ID"

private const val RECONNECTS: Int = 2

private const val LIMIT: Int = 8

private const val MANY_RECONNECTS: Int = 150

private const val DEFAULT_RECONNECTS: Int = 5

private const val HARD_RECONNECTS: Int = 1_000

private const val EVENT_ADD: String = "event: add"

private const val ID_ONE: String = "id: 1"

private const val DATA_X: String = "data: x"

private const val EVENT_STREAM: String = "text/event-stream"

private const val TOO_LONG: String = "data: 123456789\n\n"

private val events: String = listOf(EVENT_ADD, ID_ONE, "data: $NOTE", "", "data: oops", "", "").joinToString(LINE)

private val quick: Reconnection = reconnection {
    maxReconnects = RECONNECTS
    delay = 1.milliseconds
}

private fun MockRequestHandleScope.stream(
    content: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData = respond(
    content = content,
    status = status,
    headers = headersOf(name = HttpHeaders.ContentType, value = EVENT_STREAM),
)

private fun lines(vararg fields: String): String = buildList {
    addAll(fields)
    add("")
    add("")
}.joinToString(LINE)

private fun <T> items(events: List<StreamEvent<T>>): List<StreamEvent.Item<T>> =
    events.filterIsInstance<StreamEvent.Item<T>>()

private fun tooLong(): Exchanges = Exchanges(configure = { framing = framingLimits { maxEventBytes = LIMIT } }) {
    stream(TOO_LONG)
}

private fun heldBack(name: InstanceName, kind: ResilienceKind): CallRejectedException =
    object : CallRejectedException(name, kind, "held back") {}

class EventsTest : FunSpec({
    context("the events of a call") {
        test("are each event the server sends with its ID and type, and the data that is none of the type") {
            val read = Exchanges { stream(events) }.withClient { client ->
                client.events(Note.serializer(), pets).toList()
            }

            read.dropLast(1) shouldBe listOf(
                StreamEvent.Item(Note("a"), id = "1", type = "add"),
                StreamEvent.Malformed("An item of the stream is not what the document declares"),
            )
            read.last().shouldBeInstanceOf<StreamEvent.Ended>()
        }

        test("are read whole as an object of their fields, with the type message only where it is needed") {
            val content = lines(EVENT_ADD, ID_ONE, "retry: 5", DATA_X) + lines("data: y")
            val read = Exchanges { stream(content) }.withClient { client ->
                client.itemEvents(JsonObject.serializer(), pets).toList()
            }

            items(read).map { item -> item.value.toString() } shouldBe listOf(
                """{"event":"add","id":"1","retry":5,"data":"x"}""",
                """{"id":"1","retry":5,"data":"y"}""",
            )
        }

        test("are none for an answer that is no event stream, which ends with the answer") {
            val read = Exchanges { respond(content = "data: x\n\n") }.withClient { client ->
                client.events(pets).toList()
            }
            val ended = read.single().shouldBeInstanceOf<StreamEvent.Ended>()

            ended.exchange.shouldBeInstanceOf<Exchange.Answered>()
        }

        test("end with the framing failure of an event longer than the limit") {
            tooLong().withClient { client -> client.events(pets).toList() } shouldBe
                listOf(StreamEvent.Ended(Exchange.Failed(CallFailure.Framing(FramingFailure.EventTooLong))))
        }
    }

    context("a stream that reconnects") {
        test("resumes after the last event with Last-Event-ID, waiting the retry of the server, and reports it") {
            val seen = mutableListOf<String?>()
            coroutineScope {
                val bus = eventBus(this)
                bus.declare(ClientEvent.TOPIC)
                val exchanges = Exchanges(configure = { this.events = bus }) { request ->
                    seen += request.headers[LAST_EVENT_ID]
                    val first = stream(lines("retry: 1", "id: 7", "data: a")).takeIf { seen.size == 1 }
                    first ?: stream("data: b\n\n", HttpStatusCode.NoContent)
                }
                val reported = collecting(this, bus[ClientEvent.TOPIC], 1)
                val read = exchanges.withClient { client -> client.events(pets, quick).toList() }
                val ended = read.last().shouldBeInstanceOf<StreamEvent.Ended>()

                items(read).map { item -> item.value.data } shouldBe listOf("a")
                seen shouldBe listOf(null, "7")
                ended.exchange.shouldBeInstanceOf<Exchange.Answered>()
                val reconnecting = "Reconnecting(api, listPets, attempt=1, delay=1ms, isResumed=true)"
                reported.await().map(ClientEvent::toString) shouldBe listOf(reconnecting)
                bus.close()
            }
        }

        test("asks for an event again that the connection cut, wherever it cut it") {
            val whole = lines(ID_ONE, "data: a") + lines("id: 2", "data: b")
            val cuts = listOf("id: 3\n", "id: 3\ndata: c", "id: 3\ndata: c\n", "")

            cuts.forEach { cut ->
                val seen = mutableListOf<String?>()
                val exchanges = Exchanges { request ->
                    seen += request.headers[LAST_EVENT_ID]
                    stream(whole + cut).takeIf { seen.size == 1 } ?: stream("", HttpStatusCode.NoContent)
                }
                val read = exchanges.withClient { client -> client.events(pets, quick).toList() }

                items(read).map { item -> item.id } shouldBe listOf("1", "2")
                seen shouldBe listOf(null, "2")
            }
        }

        test("reconnects after a broken connection, at most as often as it may") {
            val exchanges = Exchanges { throw IOException("refused") }
            val read = exchanges.withClient { client -> client.events(pets, quick).toList() }

            read shouldBe listOf(StreamEvent.Ended(Exchange.Failed(CallFailure.Unreachable("IOException"))))
            exchanges.requests.size shouldBe RECONNECTS + 1
        }

        test("tells the meters and the logger of the application, and goes on without a logger that fails") {
            val written = RecordingLogger()
            val failing = object : Logger by written {
                override fun child(name: String): Logger = error("no child")
            }

            listOf(written, failing).forEach { logger ->
                val registry = meterRegistry()
                val exchanges = Exchanges(configure = {
                    meters = registry
                    this.logger = logger
                }) { throw IOException("down") }

                exchanges.withClient { client -> client.events(pets, quick).toList() }.size shouldBe 1

                exchanges.requests.size shouldBe RECONNECTS + 1
                val names = registry.snapshot().families.map { family -> family.descriptor.name.toString() }
                names.any { name -> "retry" in name } shouldBe true
            }
        }

        test("keeps reconnecting past the attempts one retry of kontinuity takes, and reports every reconnection") {
            val many = reconnection {
                maxReconnects = MANY_RECONNECTS
                delay = 1.milliseconds
            }
            coroutineScope {
                val bus = eventBus(this)
                bus.declare(ClientEvent.TOPIC)
                val exchanges = Exchanges(configure = {
                    this.events = bus
                    isDefaultProtection = false
                }) { throw IOException("refused") }
                val reported = collecting(this, bus[ClientEvent.TOPIC], MANY_RECONNECTS * 2 + 1)

                exchanges.withClient { client -> client.events(pets, many).toList() }

                exchanges.requests.size shouldBe MANY_RECONNECTS + 1
                val told = reported.await()
                val attempts = told.filterIsInstance<ClientEvent.Reconnecting>().map { event -> event.attempt }
                attempts shouldBe (1..MANY_RECONNECTS).toList()
                told.count { event -> event is ClientEvent.StreamEnded } shouldBe MANY_RECONNECTS + 1
                bus.close()
            }
        }

        test("connects again after the protection of the client held a connection back") {
            val held = mutableListOf<InstanceName>()
            val gate = object : Stage {
                override val name: InstanceName = InstanceName.of("gate")

                override val kind: ResilienceKind = ResilienceKind.CircuitBreaker

                override suspend fun <T> execute(block: suspend () -> T): T {
                    if (held.isEmpty()) {
                        held += name
                        throw heldBack(name, kind)
                    }
                    return block()
                }
            }
            val exchanges = Exchanges(configure = { protection = resilience("gated") { stage(gate) } }) {
                stream(lines(DATA_X))
            }

            val read = exchanges.withClient { client -> client.events(pets, quick).toList() }

            exchanges.requests.size shouldBe RECONNECTS
            items(read).size shouldBe RECONNECTS
        }

        test("replaces the last event ID the call names, and names none once the server reset it") {
            val seen = mutableListOf<List<String>?>()
            val own = pets.change { header(name = "last-event-id", value = "2") }
            val answers = listOf(lines(DATA_X), lines("id: 4", DATA_X), lines("id", DATA_X), "")
            val exchanges = Exchanges { request ->
                seen += request.headers.getAll(LAST_EVENT_ID)
                stream(answers[seen.size - 1])
            }
            val often = reconnection {
                maxReconnects = answers.size - 1
                delay = 1.milliseconds
            }

            exchanges.withClient { client -> client.events(own, often).toList() }

            seen shouldBe listOf(listOf("2"), listOf("2"), listOf("4"), null)
        }

        test("ends at once with an event beyond the limit, also when the server then goes silent") {
            val configure: ClientSettingsBuilder.() -> Unit = {
                framing = framingLimits {
                    maxEventBytes = LIMIT
                    maxRecordBytes = LIMIT * 2
                }
            }
            val silent = Exchanges(configure = configure) {
                val body = ByteChannel()
                body.writeFully("data: 12345678901234567890\n".encodeToByteArray())
                body.flush()
                val headers = headersOf(name = HttpHeaders.ContentType, value = EVENT_STREAM)
                respond(content = body, headers = headers)
            }

            val ended = withTimeout(5.seconds) {
                silent.withClient { client -> client.events(pets, quick).toList() + client.lines(pets).toList() }
            }

            ended shouldBe listOf(
                StreamEvent.Ended(Exchange.Failed(CallFailure.Framing(FramingFailure.RecordTooLong))),
                StreamEvent.Ended(Exchange.Failed(CallFailure.TooLarge(LIMIT * 2L))),
            )
            silent.requests.size shouldBe 2
        }

        test("ends for a server that refuses or ends the stream with no content") {
            val refused = Exchanges { stream("", HttpStatusCode.NotFound) }

            refused.withClient { client -> client.events(pets, quick).toList() }.size shouldBe 1
            tooLong().withClient { client -> client.events(pets, quick).toList() }.size shouldBe 1
            refused.requests.size shouldBe 1
        }

        test("never names a last event ID a header field cannot carry") {
            val seen = mutableListOf<String?>()
            val exchanges = Exchanges { request ->
                seen += request.headers[LAST_EVENT_ID]
                stream(lines("id: a" + CONTROL + "b", DATA_X))
            }

            exchanges.withClient { client -> client.events(pets, quick).toList() }

            seen shouldBe listOf(null, null, null)
        }
    }

    context("a reconnection") {
        test("reconnects five times three seconds apart by default, and refuses limits out of bounds") {
            val defaults = reconnection()

            defaults.maxReconnects shouldBe DEFAULT_RECONNECTS
            defaults.toString() shouldBe "Reconnection(maxReconnects=5, delay=3s, maximumDelay=1m)"
            shouldThrow<ValidationException> { reconnection { maxReconnects = 0 } }
            shouldThrow<ValidationException> { reconnection { delay = 2.minutes } }
            shouldThrow<ValidationException> { reconnection { maximumDelay = 2.hours } }
            Reconnection.HARD_RECONNECTS shouldBe HARD_RECONNECTS
            ServerSentEvent("x").type shouldBe "message"
        }
    }
})
