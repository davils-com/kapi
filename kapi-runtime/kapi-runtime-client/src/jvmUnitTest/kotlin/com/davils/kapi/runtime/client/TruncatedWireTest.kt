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

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.lines
import com.davils.kapi.runtime.core.destination.destinationPolicy
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.java.Java
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.io.IOException
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val HTTP: String = "http"

private const val HOST: String = "127.0.0.1"

private const val CRLF: String = "\r\n"

private const val LINE_FEED: String = "\n"

private const val LAST_CHUNK: String = CRLF + "0" + CRLF + CRLF

private const val SENT: String = "the sent part"

private const val DECLARED: Long = 4L

private const val END: Int = -1

private const val WAIT_MILLIS: Int = 5_000

private const val ACCEPT_MILLIS: Int = 30_000

private val LONGEST: Duration = 60.seconds

private const val ATTEMPTS: Int = 3

private val answers: List<String> = listOf(
    wire("Content-Length: 100", "", "first$LINE_FEED" + "cut"),
    wire("Transfer-Encoding: chunked", "", "6", "first$LINE_FEED", "40", "cut"),
)

private val whole: String = wire("Content-Length: 5", "", "whole")

private val engines: List<HttpClientEngineFactory<*>> = listOf(CIO, Java)

private val cases: List<Pair<HttpClientEngineFactory<*>, String>> =
    engines.flatMap { engine -> answers.map { answer -> engine to answer } }

private fun wire(vararg lines: String): String =
    listOf("HTTP/1.1 200 OK", "Content-Type: text/plain", *lines).joinToString(CRLF)

private fun answered(socket: Socket, answer: String) {
    val reader = socket.getInputStream().bufferedReader()
    val head = generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }
    head.forEach { line -> check(line.isNotBlank()) }
    socket.getOutputStream().write(answer.encodeToByteArray())
}

private fun received(socket: Socket, arrive: () -> Unit): String {
    val content = StringBuilder()
    val reader = socket.getInputStream().bufferedReader()
    val rest = generateSequence {
        val code = runCatching { reader.read() }.getOrDefault(END)
        code.takeIf { found -> found != END }
    }
    rest.forEach { code ->
        if (content.isEmpty()) arrive()
        content.append(code.toChar())
    }
    return content.toString()
}

private fun <R> served(server: ServerSocket, serve: (Socket) -> R): R = server.accept().use { socket ->
    socket.soTimeout = WAIT_MILLIS
    serve(socket)
}

private suspend fun <T, R> onWire(
    serves: List<(Socket) -> R>,
    engine: HttpClientEngineFactory<*> = CIO,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend (ApiClient) -> T,
): Pair<T, List<R>> = coroutineScope {
    ServerSocket(0, 1, InetAddress.getByName(HOST)).use { server ->
        server.soTimeout = ACCEPT_MILLIS
        val served = async(dispatcher) { serves.map { serve -> served(server, serve) } }
        val http = HttpClient(engine) { followRedirects = false }
        val value = http.use { found -> block(clientOf(found, server.localPort)) }
        value to served.await()
    }
}

private fun clientOf(http: HttpClient, port: Int): ApiClient = apiClient(http) {
    baseUrl = "$HTTP://$HOST:$port"
    destinations = destinationPolicy {
        schemes = setOf(HTTP)
        hosts = setOf(HOST)
    }
}

private suspend fun unfinished(): ByteChannel {
    val source = ByteChannel()
    source.writeFully(SENT.encodeToByteArray())
    source.flush()
    return source
}

private fun uploadOf(source: ByteChannel): Call = apiCall(operation = "putPet", method = "PUT") {
    path("/pets")
    upload(MediaType.OctetStream, source, null)
}

private fun declared(chunks: Flow<ByteString>): Call = apiCall(operation = "putPet", method = "PUT") {
    path("/pets")
    upload(MediaType.OctetStream, chunks, DECLARED)
}

private val reading: (Socket) -> String = { socket -> received(socket) { } }

class TruncatedWireTest : FunSpec({
    test("an answer the connection cuts on every attempt fails the call").config(timeout = LONGEST) {
        cases.forEach { [engine, answer] ->
            val cuts = List(ATTEMPTS) { { socket: Socket -> answered(socket, answer) } }
            val [exchange, _] = onWire(cuts, engine) { client -> client.execute(pets) }

            val failed = exchange.shouldBeInstanceOf<Exchange.Failed>()
            failed.failure.shouldBeInstanceOf<CallFailure.Unreachable>()
        }
    }

    test("an answer the connection cuts is asked for again").config(timeout = LONGEST) {
        cases.forEach { [engine, answer] ->
            val serves = listOf(answer, whole).map { text -> { socket: Socket -> answered(socket, text) } }
            val [exchange, _] = onWire(serves, engine) { client -> client.execute(pets) }

            exchange.shouldBeInstanceOf<Exchange.Answered>().content shouldBe "whole".encodeToByteString()
        }
    }

    test("a stream the connection cuts ends as failed and never hands out the cut line").config(timeout = LONGEST) {
        cases.forEach { [engine, answer] ->
            val serves = listOf { socket: Socket -> answered(socket, answer) }
            val [events, _] = onWire(serves, engine) { client -> client.lines(pets).toList() }

            val lines = events.filterIsInstance<StreamEvent.Item<String>>().map { item -> item.value }
            (lines - "first").shouldBeEmpty()
            val ended = events.last().shouldBeInstanceOf<StreamEvent.Ended>()
            ended.exchange.shouldBeInstanceOf<Exchange.Failed>()
        }
    }

    test("an upload whose source breaks never ends like a whole one").config(timeout = LONGEST) {
        val source = unfinished()
        val breaking = { socket: Socket -> received(socket) { source.cancel(IOException("reset")) } }
        val [exchange, sent] = onWire(listOf(breaking)) { client -> client.execute(uploadOf(source)) }

        exchange.shouldBeInstanceOf<Exchange.Failed>()
        sent.single() shouldContain "PUT /pets"
        sent.single() shouldNotContain LAST_CHUNK
    }

    test("an upload never sends more bytes than it declares").config(timeout = LONGEST) {
        val chunks = listOf("PART", "GET /other HTTP/1.1$CRLF$CRLF").map(String::encodeToByteString)
        val upload = declared(chunks.asFlow())
        val [exchange, sent] = onWire(listOf(reading)) { client -> client.execute(upload) }

        exchange.shouldBeInstanceOf<Exchange.Failed>()
        sent.single() shouldNotContain "GET /other"
    }

    test("an upload with fewer bytes than it declares fails and closes the connection").config(timeout = LONGEST) {
        val arrived = Job()
        val short = flow {
            emit("PAR".encodeToByteString())
            arrived.join()
        }
        val arriving = { socket: Socket -> received(socket) { arrived.complete() } }
        val [exchange, sent] = onWire(listOf(arriving)) { client -> client.execute(declared(short)) }

        exchange.shouldBeInstanceOf<Exchange.Failed>()
        sent.single() shouldContain "PUT /pets"
    }
})
