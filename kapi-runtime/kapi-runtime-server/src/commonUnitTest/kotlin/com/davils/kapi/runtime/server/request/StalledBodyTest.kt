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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.ServerLimits
import com.davils.kapi.runtime.server.ServerLimitsBuilder
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.answerOf
import com.davils.kapi.runtime.server.fixture.connected
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.internal.BodyCoding
import com.davils.kapi.runtime.server.internal.BodyRead
import com.davils.kapi.runtime.server.internal.BodyRefusal
import com.davils.kapi.runtime.server.internal.BodySource
import com.davils.kapi.runtime.server.internal.Departure
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.webhook.DeliveryVerifier
import com.davils.kapi.runtime.server.webhook.Verdict
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.serializer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val CRLF: String = "\r\n"

private const val MULTIPART: String = "multipart/form-data; boundary=b"

private const val OCTETS: String = "application/octet-stream"

private const val TEXT: String = "text/plain"

private const val LIMIT: Long = 1_000L

private const val RATE: Int = 100

private const val LOW_RATE: Int = 20

private const val PIECE: Int = 30

private const val PIECES: Int = 5

private const val PARTS: Int = 4

private val STALL: Duration = 200.milliseconds

private val PATIENCE: Duration = 2.seconds

private val readers: List<Triple<String, String, suspend (Input) -> Any?>> = listOf(
    Triple(first = OCTETS, second = "part") { input -> input.bytes(isRequired = true) },
    Triple(first = "application/json", second = "[1,") { input -> input.body(String.serializer(), isRequired = true) },
    Triple(first = "application/x-www-form-urlencoded", second = "a=b") { input -> input.bytes(isRequired = true) },
    Triple(first = MULTIPART, second = "--b") { input -> input.parts(isRequired = true) },
    Triple(first = OCTETS, second = "part") { input -> input.upload(isRequired = true)?.read { } },
    Triple(first = MULTIPART, second = "--b") { input -> input.multipart(isRequired = true)?.read { } },
)

private fun requestOf(type: String, part: String, missing: Int): String = listOf(
    "POST $PROBE HTTP/1.1",
    "Host: localhost",
    "Content-Type: $type",
    "Content-Length: ${part.length + missing}",
    "",
    part,
).joinToString(CRLF)

private val stalled: String = requestOf(type = TEXT, part = "part", missing = 1)

private val whole: String = requestOf(type = TEXT, part = "part", missing = 0)

private fun operationOf(isDelivery: Boolean = false, read: suspend (Input) -> Any?): Operation =
    Operation(name = "probe", method = "POST", path = PROBE, isDelivery = isDelivery) { request ->
        val input = request.input()
        val isRead = read(input) != null && input.isValid
        reply(HttpStatus.OK).takeIf { isRead } ?: input.refused()
    }

private fun limitsOf(configure: ServerLimitsBuilder.() -> Unit): ServerLimits {
    val builder = ServerLimitsBuilder()
    builder.configure()
    return builder.build()
}

private suspend fun sent(
    limits: ServerLimits,
    departure: Departure = Departure(),
    send: suspend (ByteChannel) -> Unit,
): BodyRead<Long> = coroutineScope {
    val channel = ByteChannel()
    val sender = launch { send(channel) }
    val source = BodySource(
        open = { channel },
        declaredLength = null,
        isPresent = true,
        coding = BodyCoding.Identity,
        limits = limits,
        departure = departure,
    )
    val read = source.stream(LIMIT) { }
    sender.cancelAndJoin()
    read
}

class StalledBodyTest : FunSpec({
    context("a body that stalls") {
        test("ends with 408 and gives its place back, however the handler reads it").config(timeout = 30.seconds) {
            readers.forEach { [type, part, read] ->
                onCio(
                    settings = {
                        limits {
                            maxConcurrentRequests = 1
                            maxBodyStall = STALL
                        }
                    },
                    routes = { operation(operationOf(read = read)) },
                ) { port ->
                    val answer = connected(port, requestOf(type = type, part = part, missing = 1), block = ::answerOf)

                    answer shouldStartWith "HTTP/1.1 408"
                    answer shouldContain ServerCodes.TOO_SLOW
                    eventually(5.seconds) { statusLineOf(port, requestOf(type, "", 0)) shouldContain " 400 " }
                }
            }
        }

        test("ends with 408 before a delivery is verified").config(timeout = 20.seconds) {
            val delivery = operationOf(isDelivery = true) { input -> input.bytes(isRequired = true) }

            onCio(
                settings = {
                    verifier = DeliveryVerifier { _, _ -> Verdict.Accepted }
                    limits { maxBodyStall = STALL }
                },
                routes = { operation(delivery) },
            ) { port ->
                val answer = connected(port, stalled, block = ::answerOf)

                answer shouldStartWith "HTTP/1.1 408"
            }
        }

        test("gives its place back once the client left").config(timeout = 20.seconds) {
            onCio(
                settings = { limits { maxConcurrentRequests = 1 } },
                routes = { operation(operationOf { input -> input.bytes(isRequired = true) }) },
            ) { port ->
                connected(port, stalled) { }

                eventually(5.seconds) {
                    statusLineOf(port, whole) shouldContain " 200 "
                }
            }
        }

        test("is incomplete once the client left, even when the engine never ends the body") {
            val departure = Departure()
            val started = TimeSource.Monotonic.markNow()

            val read = sent(limitsOf { maxBodyStall = 1.minutes }, departure) { departure.leave() }

            read shouldBe BodyRead.Refused(BodyRefusal.Incomplete)
            started.elapsedNow() shouldBeLessThan 10.seconds
        }
    }

    context("a body that arrives slowly") {
        test("is read to its end as long as it keeps the rate") {
            val limits = limitsOf {
                maxBodyStall = PATIENCE
                minBodyRate = LOW_RATE
            }

            val read = sent(limits) { channel ->
                repeat(PIECES) {
                    channel.writeFully(ByteArray(PIECE))
                    channel.flush()
                    delay(PATIENCE / PARTS)
                }
                channel.flushAndClose()
            }

            read shouldBe BodyRead.Read(PIECES * PIECE.toLong())
        }

        test("is refused below the rate, although no pause is too long") {
            val limits = limitsOf {
                maxBodyStall = STALL
                minBodyRate = RATE
            }

            val read = sent(limits) { channel ->
                while (true) {
                    channel.writeFully(ByteArray(1))
                    channel.flush()
                    delay(STALL / 4)
                }
            }

            read shouldBe BodyRead.Refused(BodyRefusal.TooSlow)
        }
    }
})
