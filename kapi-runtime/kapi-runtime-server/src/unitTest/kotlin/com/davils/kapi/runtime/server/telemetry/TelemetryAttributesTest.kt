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

package com.davils.kapi.runtime.server.telemetry

import com.davils.kapi.runtime.server.ServerViolationCodes
import com.davils.kapi.runtime.server.channel
import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.MessageCodec
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.RecordingTracer
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.meterRegistry
import com.davils.kollect.core.snapshot.FamilySnapshot
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.server.routing.Route
import io.ktor.websocket.close
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets

private const val PATH: String = "/ok"

private const val ROOM: String = "/room"

private const val OK: Int = 200

private const val EXPOSURE: String = "exposure"

private const val MESH: String = "mesh"

private const val CELL: String = "cell"

private const val EUROPE: String = "eu-1"

private const val VALUE: String = "v"

private const val REQUESTS: String = "kapi.server.requests"

private const val DURATION: String = "kapi.server.request.duration"

private const val SESSIONS: String = "kapi.server.channel.sessions"

private const val STEP: Double = 0.01

private const val FIXED_BOUNDS: Int = 3

private val invalidAttribute: List<ViolationCode> = listOf(ServerViolationCodes.TELEMETRY_ATTRIBUTE_INVALID)

private val invalidBounds: List<ViolationCode> = listOf(ServerViolationCodes.DURATION_BOUNDS_INVALID)

private val invalidKeys: List<String> = listOf(
    "",
    "Exposure",
    "exposure-x",
    "9lives",
    "le",
    "quantile",
    "otel.scope",
    "operation",
    "outcome",
    "channel",
    "a..b",
    "ex posure",
)

private val longest: String = "m".repeat(TelemetrySettings.MAX_ATTRIBUTE_LENGTH)

private val invalidValues: List<String> = listOf("", "   ", longest + "m", "me\nsh", "mesh\u0000", "mésh", "mesh​")

private val served: Operation = Operation(name = "ok", method = "GET", path = PATH) { reply(OK) }

private val room: ChannelEndpoint<Note, Note> = ChannelEndpoint(
    name = "room",
    path = ROOM,
    receive = MessageCodec(Note.serializer()),
    send = MessageCodec(Note.serializer()),
) { }

private val routes: Route.() -> Unit = {
    operation(served)
    channel(room)
}

private fun codesOf(configure: TelemetrySettingsBuilder.() -> Unit): List<ViolationCode> {
    val failure = shouldThrow<ValidationException> {
        val builder = TelemetrySettingsBuilder()
        builder.configure()
        builder.build()
    }
    return failure.report.violations.map { violation -> violation.code }
}

private fun built(configure: TelemetrySettingsBuilder.() -> Unit): TelemetrySettings {
    val builder = TelemetrySettingsBuilder()
    builder.configure()
    return builder.build()
}

private fun boundsOf(count: Int): ExplicitBounds = ExplicitBounds.of(List(count) { index -> (index + 1) * STEP })

private fun familiesOf(registry: MeterRegistry): Map<String, FamilySnapshot> {
    val families = registry.snapshot().families
    return families.associateBy { family -> family.descriptor.name.value }
}

private fun labelsOf(families: Map<String, FamilySnapshot>, name: String): List<String> {
    val point = families.getValue(name).points.single()
    return point.labels.values
}

class TelemetryAttributesTest : FunSpec({
    context("the constant attributes of a server") {
        test("label every series of its meters and every span, after the labels of the server") {
            val registry = meterRegistry()
            val tracer = RecordingTracer()
            val settings: TelemetrySettingsBuilder.() -> Unit = {
                meters(registry)
                this.tracer = tracer
                attribute(name = EXPOSURE, value = MESH)
                attribute(name = CELL, value = EUROPE)
            }
            serve(settings = { telemetry(settings) }, routes = routes) {
                client.get(PATH)
                createClient { install(ClientWebSockets) }.use { sockets -> sockets.webSocket(ROOM) { close() } }
            }
            val families = familiesOf(registry)
            val span = tracer.spans.single()

            labelsOf(families, REQUESTS) shouldBe listOf("ok", "success", MESH, EUROPE)
            labelsOf(families, DURATION) shouldBe listOf("ok", MESH, EUROPE)
            labelsOf(families, SESSIONS) shouldBe listOf("room", MESH, EUROPE)
            span.attributes.toList() shouldContainAll listOf(EXPOSURE to MESH, CELL to EUROPE)
        }

        test("are kept in the order they were set") {
            val settings = built {
                attribute(name = "b", value = "2")
                attribute(name = "a", value = "1")
            }

            settings.attributes.toList() shouldBe listOf("b" to "2", "a" to "1")
            settings.toString() shouldBe "TelemetrySettings(meters=false, events=false, attributes=2)"
        }

        test("are at most four, and a fifth is refused") {
            val most = built {
                repeat(TelemetrySettings.MAX_ATTRIBUTES) { index -> attribute(name = "key$index", value = VALUE) }
            }

            most.attributes.size shouldBe TelemetrySettings.MAX_ATTRIBUTES
            codesOf {
                repeat(TelemetrySettings.MAX_ATTRIBUTES + 1) { index -> attribute(name = "key$index", value = VALUE) }
            } shouldBe invalidAttribute
        }

        test("refuse a key that is no label key, a key of kollect or the server, and a repeated key") {
            invalidKeys.forEach { key -> codesOf { attribute(name = key, value = MESH) } shouldBe invalidAttribute }
            codesOf {
                attribute(name = EXPOSURE, value = MESH)
                attribute(name = EXPOSURE, value = "ipc")
            } shouldBe invalidAttribute
        }

        test("take printable values of 64 characters at most, and refuse one past it") {
            built { attribute(name = EXPOSURE, value = longest) }.attributes[EXPOSURE] shouldBe longest
            invalidValues.forEach { value ->
                codesOf { attribute(name = EXPOSURE, value = value) } shouldBe invalidAttribute
            }
        }
    }

    context("the bounds of the request durations") {
        test("fix the buckets of the timer of a server") {
            val registry = meterRegistry()
            val settings: TelemetrySettingsBuilder.() -> Unit = {
                meters(registry)
                durationBounds(boundsOf(FIXED_BOUNDS))
            }
            serve(settings = { telemetry(settings) }, routes = { operation(served) }) {
                client.get(PATH)
            }
            val timer = familiesOf(registry).getValue(DURATION)

            timer.descriptor.bounds shouldBe boundsOf(FIXED_BOUNDS)
        }

        test("are 1 to 24 bounds, and 25 or none are refused") {
            val most = built { durationBounds(boundsOf(TelemetrySettings.MAX_DURATION_BOUNDS)) }

            most.durationBounds shouldBe boundsOf(TelemetrySettings.MAX_DURATION_BOUNDS)
            built { durationBounds(boundsOf(1)) }.durationBounds shouldBe boundsOf(1)
            built { }.durationBounds shouldBe null
            codesOf { durationBounds(boundsOf(TelemetrySettings.MAX_DURATION_BOUNDS + 1)) } shouldBe invalidBounds
            codesOf { durationBounds(boundsOf(0)) } shouldBe invalidBounds
        }
    }
})
