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

package com.davils.kapi.runtime.client

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.Timeout
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.events
import com.davils.kapi.runtime.client.stream.lines
import com.davils.kapi.runtime.client.stream.reconnection
import com.davils.kapi.runtime.core.destination.destinationPolicy
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.java.Java
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.encodeToByteString
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val HTTP: String = "http"

private const val HOST: String = "127.0.0.1"

private const val CRLF: String = "\r\n"

private const val EVENT: String = "data: 1\n\n"

private const val LINES: Int = 5

private const val STEP_MILLIS: Long = 150

private const val CIO_LIMIT_MILLIS: Long = 300

private val SILENCE: Duration = 4.seconds

private val eventHead: String = head("Content-Type: text/event-stream", "Connection: close")

private val timedOut: Exchange = Exchange.Failed(CallFailure.TimedOut)

private val again = reconnection {
    maxReconnects = 1
    delay = 1.milliseconds
}

private fun head(vararg fields: String): String = listOf("HTTP/1.1 200 OK", *fields, "", "").joinToString(CRLF)

private fun send(socket: Socket, text: String) {
    val output = socket.getOutputStream()
    output.write(text.encodeToByteArray())
    output.flush()
}

private fun skipHead(socket: Socket) {
    val reader = socket.getInputStream().bufferedReader()
    val lines = generateSequence { reader.readLine() }
    check(lines.takeWhile { line -> line.isNotEmpty() }.any())
}

private fun silentAfterFirst(socket: Socket) {
    skipHead(socket)
    send(socket, eventHead + EVENT)
    check(socket.getInputStream().read() < 0)
}

private fun slowly(socket: Socket) {
    skipHead(socket)
    send(socket, eventHead)
    repeat(LINES) { number ->
        Thread.sleep(STEP_MILLIS)
        send(socket, "$number\n")
    }
}

private fun late(socket: Socket) {
    skipHead(socket)
    Thread.sleep(CIO_LIMIT_MILLIS * 2)
    send(socket, head("Content-Length: 2", "Connection: close") + "ok")
    socket.shutdownOutput()
    socket.getInputStream().readAllBytes()
}

private suspend fun <T> served(
    http: HttpClient,
    timeout: Timeout,
    serve: (Socket) -> Unit,
    block: suspend (ApiClient) -> T,
): Pair<T, Int> = ServerSocket(0, 1, InetAddress.getByName(HOST)).use { server ->
    val connections = AtomicInteger()
    thread(isDaemon = true) {
        val sockets = generateSequence { runCatching { server.accept() }.getOrNull() }
        sockets.forEach { socket ->
            connections.incrementAndGet()
            val served = socket.use { open -> runCatching { serve(open) } }
            check(served.isSuccess || socket.isClosed)
        }
    }
    http.use { engine -> block(clientOf(engine, server.localPort, timeout)) to connections.get() }
}

private fun clientOf(http: HttpClient, port: Int, limits: Timeout): ApiClient = apiClient(http) {
    baseUrl = "$HTTP://$HOST:$port"
    timeout = limits
    isDefaultResilience = false
    destinations = destinationPolicy {
        schemes = setOf(HTTP)
        hosts = setOf(HOST)
    }
}

private fun cio(): HttpClient = HttpClient(CIO) {
    followRedirects = false
    engine { requestTimeout = CIO_LIMIT_MILLIS }
}

private fun java(): HttpClient = HttpClient(Java) { followRedirects = false }

private fun lateSource(dispatcher: CoroutineDispatcher = Dispatchers.IO): ByteReadChannel {
    val source = CoroutineScope(dispatcher).writer {
        delay(CIO_LIMIT_MILLIS * 2)
        channel.writeFully("sent".encodeToByteArray())
    }
    return source.channel
}

class EngineTimeoutTest : FunSpec({
    val engines = mapOf("CIO" to ::cio, "Java" to ::java)

    engines.forEach { [name, engine] ->
        test("a server that goes silent ends the call on $name after the pause").config(timeout = 60.seconds) {
            val pause = Timeout(socket = SILENCE)

            val [exchange, _] = served(engine(), pause, ::silentAfterFirst) { client -> client.execute(pets) }
            val [events, connections] = served(engine(), pause, ::silentAfterFirst) { client ->
                client.events(pets, again).toList()
            }

            exchange shouldBe timedOut
            events.last() shouldBe StreamEvent.Ended(timedOut)
            events.count { event -> event is StreamEvent.Item } shouldBe 2
            connections shouldBe 2
        }

        test("a stream on $name lasts as long as the server sends").config(timeout = 20.seconds) {
            listOf(Timeout(), Timeout(socket = 5.seconds)).forEach { limits ->
                val [events, _] = served(engine(), limits, ::slowly) { client -> client.lines(pets).toList() }

                events.count { event -> event is StreamEvent.Item } shouldBe LINES
                val ended = events.last().shouldBeInstanceOf<StreamEvent.Ended>()
                ended.exchange.shouldBeInstanceOf<Exchange.Answered>()
            }
        }

        test("a call on $name lasts as long as its own time allows").config(timeout = 20.seconds) {
            val upload = apiCall(operation = "putPet", method = "PUT") {
                path("/pets")
                upload(MediaType.OctetStream, lateSource(), null)
            }

            listOf(pets, upload).forEach { call ->
                val limits = Timeout(request = 1.minutes)
                val [exchange, _] = served(engine(), limits, ::late) { client -> client.execute(call) }

                exchange.shouldBeInstanceOf<Exchange.Answered>().content shouldBe "ok".encodeToByteString()
            }
        }
    }
})
