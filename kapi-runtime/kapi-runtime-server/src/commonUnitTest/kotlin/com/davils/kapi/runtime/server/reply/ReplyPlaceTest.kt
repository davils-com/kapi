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

package com.davils.kapi.runtime.server.reply

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.admission.AdmissionDecision
import com.davils.kapi.runtime.server.admission.OperationAdmission
import com.davils.kapi.runtime.server.admission.RecordingPermit
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.answerToCut
import com.davils.kapi.runtime.server.fixture.connected
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.server.routing.Route
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SERVED: String = " 200 "

private const val REFUSED: String = " 503 "

private const val CRLF: String = "\r\n"

private const val WHOLE: String = ":whole"

private const val OTHER: String = "/other"

private const val LARGE: Int = 32 * 1_024 * 1_024

private const val SLOW: Int = 12

private val soon: Duration = 5.seconds

private val brief: Duration = 200.milliseconds

private val pause: Duration = 150.milliseconds

private val longPause: Duration = 1_500.milliseconds

private val patience: Duration = 6.seconds

private fun get(path: String = PROBE): String =
    listOf("GET $path HTTP/1.1", "Host: localhost", "", "").joinToString(CRLF)

private fun <T> quiet(first: T, ended: CompletableDeferred<Unit>): Flow<T> = flow {
    emit(first)
    ending(ended)
}

private suspend fun ending(ended: CompletableDeferred<Unit>) {
    try {
        awaitCancellation()
    } finally {
        ended.complete(Unit)
    }
}

private fun quietReplies(ended: CompletableDeferred<Unit>): List<Reply> = listOf(
    reply(OK) { stream(MediaType.OctetStream, quiet("ab".encodeToByteString(), ended)) },
    reply(OK) { lines(Note.serializer(), quiet(Note("a"), ended)) },
    reply(OK) { events { ending(ended) } },
    reply(OK) { events(Note.serializer(), quiet(Note("a"), ended)) },
)

private fun steadyReply(beats: Int, between: Duration = pause): Reply = reply(OK) {
    events {
        repeat(beats) {
            delay(between)
            comment("kept")
        }
        comment("whole")
    }
}

private fun largeReply(): Reply = reply(OK) { bytes(MediaType.OctetStream, ByteString(ByteArray(LARGE))) }

private fun Route.serving(answer: Reply, path: String = PROBE, isStreaming: Boolean = false) {
    operation(Operation(name = path.drop(1), method = "GET", path = path, isStreaming = isStreaming) { answer })
}

private suspend fun headOf(input: ByteReadChannel): String = input.readLine().orEmpty()

private suspend fun awaitLine(input: ByteReadChannel, expected: String) {
    do {
        val line = checkNotNull(input.readLine()) { "The stream ended before $expected" }
    } while (line != expected)
}

private fun settingsOf(streams: Int, requests: Int = 1): ServerSettingsBuilder.() -> Unit = {
    limits {
        maxConcurrentStreams = streams
        maxConcurrentRequests = requests
    }
}

class ReplyPlaceTest : FunSpec({
    context("a stream") {
        test("keeps a place of the streams and none of the requests until it ends").config(timeout = 20.seconds) {
            listOf(false, true).forEach { isStreaming ->
                val held = reply(OK) { events { awaitCancellation() } }

                onCio(settings = settingsOf(streams = 2), routes = { serving(held, PROBE, isStreaming) }) { port ->
                    connected(port, get()) { first ->
                        headOf(first) shouldContain SERVED
                        connected(port, get()) { second ->
                            headOf(second) shouldContain SERVED
                            statusLineOf(port, get()) shouldContain REFUSED
                        }
                        eventually(soon) { statusLineOf(port, get()) shouldContain SERVED }
                    }
                }
            }
        }

        test("ends once its client left, whatever it writes, and gives everything back").config(timeout = 30.seconds) {
            repeat(quietReplies(CompletableDeferred()).size) { index ->
                val ended = CompletableDeferred<Unit>()
                val permit = RecordingPermit()
                val admission = OperationAdmission { _, _, _ -> AdmissionDecision.Admitted(permit) }

                onCio(
                    settings = { admission(admission) },
                    routes = { serving(quietReplies(ended)[index]) },
                ) { port ->
                    connected(port, get()) { input -> headOf(input) shouldContain SERVED }

                    ended.await()
                    eventually(soon) { permit.releases shouldBe 1 }
                    permit.completions shouldBe emptyList()
                }
            }
        }

        test("ends when it writes nothing for too long").config(timeout = 20.seconds) {
            val ended = CompletableDeferred<Unit>()
            val silent = reply(OK) { stream(MediaType.OctetStream, quiet("ab".encodeToByteString(), ended)) }

            onCio(settings = { limits { maxStreamIdle = brief } }, routes = { serving(silent) }) { port ->
                connected(port, get()) { input ->
                    headOf(input) shouldContain SERVED
                    ended.await()
                }
            }
        }

        test("goes on for longer than that while it writes").config(timeout = 60.seconds) {
            val steady = steadyReply(SLOW / 2, longPause)

            onCio(settings = { limits { maxStreamIdle = patience } }, routes = { serving(steady) }) { port ->
                connected(port, get()) { input -> awaitLine(input, WHOLE) }
            }
        }

        test("still reaches a client that only closed its sending side").config(timeout = 20.seconds) {
            onCio(routes = { serving(steadyReply(SLOW)) }) { port -> answerToCut(port, get()) shouldContain WHOLE }
        }
    }

    context("server-sent events") {
        test("beat as the server is set to when they name no heartbeat").config(timeout = 20.seconds) {
            val quiet = reply(OK) { events { awaitCancellation() } }

            onCio(settings = { heartbeat = brief }, routes = { serving(quiet) }) { port ->
                connected(port, get()) { input ->
                    awaitLine(input, ":")
                }
            }
        }
    }

    context("a large reply") {
        test("keeps its place until the client has read it or left").config(timeout = 20.seconds) {
            onCio(settings = settingsOf(streams = 1), routes = {
                serving(largeReply())
                serving(reply(OK), OTHER)
            }) { port ->
                connected(port, get()) { input ->
                    headOf(input) shouldContain SERVED
                    statusLineOf(port, get()) shouldContain REFUSED
                    statusLineOf(port, get(OTHER)) shouldContain SERVED
                }
                eventually(soon) { statusLineOf(port, get()) shouldContain SERVED }
            }
        }

        test("ends when the client reads nothing for too long").config(timeout = 20.seconds) {
            onCio(
                settings = {
                    limits {
                        maxConcurrentRequests = 1
                        maxStreamIdle = brief
                    }
                },
                routes = { serving(largeReply()) },
            ) { port ->
                connected(port, get()) { input ->
                    headOf(input) shouldContain SERVED
                    eventually(soon) { statusLineOf(port, get()) shouldContain SERVED }
                }
            }
        }
    }
})
