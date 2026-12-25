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

package com.davils.kapi.runtime.client.channel

import com.davils.kapi.runtime.client.ClientEvent
import com.davils.kapi.runtime.client.ClientSettingsBuilder
import com.davils.kapi.runtime.client.apiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallBuilder
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.channel.fixture.Handshake
import com.davils.kapi.runtime.client.channel.fixture.Line
import com.davils.kapi.runtime.client.channel.fixture.answer
import com.davils.kapi.runtime.client.channel.fixture.clientOf
import com.davils.kapi.runtime.client.channel.fixture.socketClient
import com.davils.kapi.runtime.client.channel.fixture.switched
import com.davils.kapi.runtime.client.channel.fixture.withHandshakes
import com.davils.kapi.runtime.client.dpop.DpopProofs
import com.davils.kapi.runtime.client.dpop.dpopProofs
import com.davils.kapi.runtime.client.fixture.SignIn
import com.davils.kapi.runtime.client.fixture.Spans
import com.davils.kapi.runtime.client.fixture.StallingTokens
import com.davils.kapi.runtime.client.fixture.Tokens
import com.davils.kapi.runtime.client.fixture.collecting
import com.davils.kapi.runtime.client.pipeline.CallPhase
import com.davils.kapi.runtime.client.redirect.redirectPolicy
import com.davils.kapi.runtime.client.retry.CallProtection
import com.davils.kollect.core.meterRegistry
import com.davils.kollect.core.name.MetricName
import com.davils.konfetti.core.eventBus
import com.davils.kontinuity.circuitbreaker.circuitBreaker
import com.davils.kontinuity.circuitbreaker.countBased
import com.davils.kontinuity.policy.resilience
import com.davils.krypt.core.algorithm.KeyType
import com.davils.krypt.jose.JoseKey
import com.davils.krypt.jose.jws.JwsAlgorithm
import com.davils.krypt.primitive.Crypto
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.decodeToString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SCHEME: String = "bearer"

private const val SWITCHING: Int = 101

private const val FOUND: Int = 302

private const val UNAUTHORIZED: Int = 401

private const val UNAVAILABLE: Int = 503

private const val REFUSED: String = "401 Unauthorized"

private const val LATE_MILLIS: Long = 300

private val spec: ChannelSpec<Line, Line> = ChannelSpec(Line.serializer(), Line.serializer())

private val closed: ChannelClose = ChannelClose(code = CloseKind.Normal.code)

private fun chat(configure: CallBuilder.() -> Unit = {}): Call = apiCall(operation = "chat", method = "GET") {
    path("/chat")
    configure()
}

private val secured: Call = chat { security(listOf(SecurityUse(SCHEME, CredentialPlacement.Bearer))) }

private val signIn: Call = apiCall(operation = "signIn", method = "POST") { path("/login") }

private fun contentOf(exchange: Exchange): String? {
    val answered = exchange as? Exchange.Answered
    return answered?.run { content.decodeToString() }
}

private suspend fun opened(
    answers: List<(Map<String, String>) -> String?>,
    call: Call = chat(),
    channel: ChannelSpec<Line, Line> = spec,
    timeout: Duration? = 5.seconds,
    configure: ClientSettingsBuilder.() -> Unit = {},
): Pair<ChannelOutcome<String>, List<Handshake>> = withHandshakes(answers) { port ->
    socketClient().use { http ->
        val client = clientOf(http = http, port = port, timeout = timeout, configure = configure)
        client.channel(call, channel) {
            incoming.collect { _ -> }
            "open"
        }
    }
}

private suspend fun proofs(): DpopProofs {
    val crypto = Crypto()
    val pair = crypto.keys.generate(KeyType.P256)
    return dpopProofs(
        crypto = crypto,
        key = JoseKey.Private(pair.privateKey),
        publicKey = pair.publicKey,
        algorithm = JwsAlgorithm.ES256,
    )
}

private val silent: (Map<String, String>) -> String? = { _ -> null }

private fun late(): (Map<String, String>) -> String? {
    val switching = switched()
    return { headers ->
        Thread.sleep(LATE_MILLIS)
        switching(headers)
    }
}

class ChannelOpeningTest : FunSpec({
    context("the interceptors of a client") {
        test("run in every phase when a channel opens, and their headers arrive").config(timeout = 20.seconds) {
            val phases = mutableListOf<CallPhase>()

            val [outcome, seen] = opened(listOf(switched())) {
                CallPhase.entries.forEach { phase ->
                    intercept(phase, phase.name) { trip ->
                        phases += phase
                        val named = trip.withCall(trip.call.change { header(name = "X-$phase", value = "1") })
                        named.takeIf { phase != CallPhase.Receive } ?: trip
                    }
                }
            }

            outcome shouldBe ChannelOutcome.Completed("open", closed)
            phases shouldBe CallPhase.entries
            val names = seen.single().headers.keys
            names.filter { name -> name.startsWith("x-") } shouldBe listOf("x-prepare", "x-authorize", "x-send")
        }

        test("keep a channel closed when one aborts, before and after the handshake").config(timeout = 20.seconds) {
            val [before, unseen] = opened(emptyList()) {
                intercept(CallPhase.Prepare, "guard") { _ -> error("no") }
            }
            val [after, seen] = opened(listOf(switched())) {
                intercept(CallPhase.Receive, "judge") { _ -> error("no") }
            }

            before shouldBe ChannelOutcome.Failed(CallFailure.Aborted("guard"))
            after shouldBe ChannelOutcome.Failed(CallFailure.Aborted("judge"))
            unseen shouldBe emptyList()
            seen.single().isClosed shouldBe true
        }
    }

    context("the telemetry of a client") {
        test("counts and traces a channel that opens and one that does not").config(timeout = 20.seconds) {
            val registry = meterRegistry()
            val spans = Spans()
            val telemetry: ClientSettingsBuilder.() -> Unit = {
                meters = registry
                tracer = spans
            }

            opened(listOf(switched()), configure = telemetry)
            opened(listOf(answer("503 Service Unavailable")), configure = telemetry)

            val family = registry.snapshot().family(MetricName.of("kapi.client.calls"))
            val points = family?.points.orEmpty()
            val calls = spans.recorded.filter { span -> span.operation == "kapi.client.call" }
            points.map { point -> point.labels.values.last() }.toSet() shouldBe setOf("success", "server_error")
            calls.map { span -> span.attributes["http.response.status_code"] } shouldBe listOf("101", "503")
        }
    }

    context("a circuit breaker of a client") {
        test("judges a handshake by the head of its answer, and keeps the next one back").config(timeout = 20.seconds) {
            val breaker = circuitBreaker(name = "handshakes") {
                results = CallProtection.results
                slidingWindow = countBased(1)
                minimumNumberOfCalls = 1
            }
            val guarded = resilience(name = "guarded") { circuitBreaker(breaker) }

            val [first, _] = opened(listOf(switched())) { protection = guarded }
            val [refused, _] = opened(listOf(answer("503 Service Unavailable"))) { protection = guarded }
            val [kept, unseen] = opened(emptyList()) { protection = guarded }

            first shouldBe ChannelOutcome.Completed("open", closed)
            refused shouldBe ChannelOutcome.Failed(CallFailure.HandshakeRefused(UNAVAILABLE))
            kept shouldBe ChannelOutcome.Failed(CallFailure.Rejected("circuit-breaker"))
            unseen shouldBe emptyList()
        }
    }

    context("a handshake answered with 401") {
        test("goes out once more with a new token and reports it").config(timeout = 20.seconds) {
            coroutineScope {
                val bus = eventBus(this)
                bus.declare(ClientEvent.TOPIC)
                val reported = collecting(this, bus[ClientEvent.TOPIC], 1)

                val [outcome, seen] = opened(listOf(answer(REFUSED), switched()), call = secured) {
                    credentials = credentials { scheme(SCHEME, Tokens(listOf("t1", "t2"))) }
                    events = bus
                }

                outcome shouldBe ChannelOutcome.Completed("open", closed)
                seen.map { handshake -> handshake.headers["authorization"] } shouldBe listOf("Bearer t1", "Bearer t2")
                val event = reported.await().single()
                event.shouldBeInstanceOf<ClientEvent.Refreshed>()
                bus.close()
            }
        }

        test("ends the attempt when the new token is refused too").config(timeout = 20.seconds) {
            val [outcome, seen] = opened(listOf(answer(REFUSED), answer(REFUSED)), call = secured) {
                credentials = credentials { scheme(SCHEME, Tokens(listOf("t1", "t2", "t3"))) }
            }

            outcome shouldBe ChannelOutcome.Failed(CallFailure.HandshakeRefused(UNAUTHORIZED))
            seen.size shouldBe 2
        }

        test("goes out once more with the DPoP nonce the server asks for").config(timeout = 20.seconds) {
            val proofs = proofs()
            val challenge = answer(REFUSED, "WWW-Authenticate: DPoP error=\"use_dpop_nonce\"", "DPoP-Nonce: n-1")

            val [outcome, seen] = opened(listOf(challenge, switched()), call = secured) {
                credentials = credentials { scheme(SCHEME, Tokens(listOf("t1"))) }
                dpop(SCHEME, proofs)
            }

            outcome shouldBe ChannelOutcome.Completed("open", closed)
            seen.map { handshake -> handshake.headers["dpop"] }.toSet().size shouldBe 2
        }
    }

    context("a call a handshake needs for its credentials") {
        test("is sent as a call of its own, not as another handshake").config(timeout = 20.seconds) {
            HttpClient(MockEngine { _ -> respond("t7") }) { followRedirects = false }.use { http ->
                val login = apiClient(http) { baseUrl = "https://login.example.com" }
                val source = SignIn(held = null) { contentOf(login.execute(signIn)) }

                val [outcome, seen] = opened(listOf(switched()), call = secured) {
                    credentials = credentials { scheme(SCHEME, source) }
                }

                outcome shouldBe ChannelOutcome.Completed("open", closed)
                seen.single().headers["authorization"] shouldBe "Bearer t7"
            }
        }
    }

    context("a handshake that takes too long") {
        test("leaves no connection open, whether the answer never comes or comes late").config(timeout = 20.seconds) {
            val answers: List<(Map<String, String>) -> String?> = listOf({ _ -> null }, late())

            answers.forEach { answer ->
                val [outcome, seen] = opened(listOf(answer), timeout = 100.milliseconds)

                outcome shouldBe ChannelOutcome.Failed(CallFailure.TimedOut)
                seen.single().isClosed shouldBe true
            }
        }

        test("ends while it still waits for the credentials of the call").config(timeout = 20.seconds) {
            val quick = channelSettings { handshakeTimeout = 100.milliseconds }
            val patient = ChannelSpec(Line.serializer(), Line.serializer(), settings = quick)
            val stalling: ClientSettingsBuilder.() -> Unit = {
                credentials = credentials { scheme(SCHEME, StallingTokens()) }
            }

            listOf(spec to 100.milliseconds, patient to null).forEach { [channel, timeout] ->
                val [outcome, seen] = opened(
                    answers = emptyList(),
                    call = secured,
                    channel = channel,
                    timeout = timeout,
                    configure = stalling,
                )

                outcome shouldBe ChannelOutcome.Failed(CallFailure.TimedOut)
                seen shouldBe emptyList()
            }
        }

        test("leaves no connection open when its caller gives up").config(timeout = 20.seconds) {
            val [outcome, seen] = withHandshakes(listOf(silent)) { port ->
                socketClient().use { http ->
                    val client = clientOf(http = http, port = port, timeout = null)
                    withTimeoutOrNull(100.milliseconds) { client.channel(chat(), spec) { } }
                }
            }

            outcome shouldBe null
            seen.single().isClosed shouldBe true
        }

        test("heeds the time of the call before that of the client, in both directions").config(timeout = 20.seconds) {
            val short = chat { timeout(request = 100.milliseconds) }
            val long = chat { timeout(request = 5.seconds) }

            opened(listOf(silent), call = short).first shouldBe ChannelOutcome.Failed(CallFailure.TimedOut)
            opened(listOf(late()), call = long, timeout = 100.milliseconds).first shouldBe
                ChannelOutcome.Completed("open", closed)
        }

        test("heeds the time of the channel when nothing else limits it").config(timeout = 20.seconds) {
            val quick = ChannelSpec(
                sendSerializer = Line.serializer(),
                receiveDeserializer = Line.serializer(),
                settings = channelSettings { handshakeTimeout = 100.milliseconds },
            )
            val patient = ChannelSpec(
                sendSerializer = Line.serializer(),
                receiveDeserializer = Line.serializer(),
                settings = channelSettings { closeTimeout = 10.milliseconds },
            )

            opened(listOf(silent), channel = quick, timeout = null).first shouldBe
                ChannelOutcome.Failed(CallFailure.TimedOut)
            opened(listOf(late()), channel = patient, timeout = null).first shouldBe
                ChannelOutcome.Completed("open", closed)
        }
    }

    context("a server that agrees to an extension") {
        test("gets no channel, since the extension unpacks before the limits apply").config(timeout = 20.seconds) {
            val [outcome, _] = opened(listOf(switched("Sec-WebSocket-Extensions: permessage-deflate")))

            outcome shouldBe ChannelOutcome.Failed(CallFailure.ChannelSettingRefused("extensions"))
        }
    }

    context("a server that answers the handshake with something else") {
        test("gets no channel for a protocol nobody offered").config(timeout = 20.seconds) {
            val [outcome, _] = opened(listOf(switched("Sec-WebSocket-Protocol: other")))

            outcome shouldBe ChannelOutcome.Failed(CallFailure.HandshakeRefused(SWITCHING))
        }

        test("is not followed to another place, whatever the redirects of the client").config(timeout = 20.seconds) {
            val [outcome, seen] = opened(listOf(answer("302 Found", "Location: /other"))) {
                redirects = redirectPolicy()
            }

            outcome shouldBe ChannelOutcome.Failed(CallFailure.HandshakeRefused(FOUND))
            seen.size shouldBe 1
        }
    }
})
