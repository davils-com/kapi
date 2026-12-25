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

package com.davils.kapi.runtime.client.channel.fixture

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.DataInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.experimental.xor
import kotlin.io.encoding.Base64

private const val CRLF: String = "\r\n"

private const val GUID: String = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

private const val KEY: String = "sec-websocket-key"

private const val WAIT_MILLIS: Int = 5_000

private const val END: Int = -1

private const val CLOSE: Int = 0x88

private const val LENGTH_BITS: Int = 0x7F

private val normalClose: ByteArray = byteArrayOf(0x88.toByte(), 0x02, 0x03, 0xE8.toByte())

internal data class Handshake(val headers: Map<String, String>, val isClosed: Boolean)

internal fun answer(status: String, vararg headers: String): (Map<String, String>) -> String =
    { _ -> listOf("HTTP/1.1 $status", *headers, "Content-Length: 0", "Connection: close", "", "").joinToString(CRLF) }

internal fun switched(vararg headers: String): (Map<String, String>) -> String = { request ->
    val digest = MessageDigest.getInstance("SHA-1").digest((request.getValue(KEY) + GUID).encodeToByteArray())
    val accept = "Sec-WebSocket-Accept: " + Base64.encode(digest)
    val status = "HTTP/1.1 101 Switching Protocols"
    listOf(status, "Upgrade: websocket", "Connection: Upgrade", accept, *headers, "", "").joinToString(CRLF)
}

internal suspend fun <T> withHandshakes(
    answers: List<(Map<String, String>) -> String?>,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend (Int) -> T,
): Pair<T, List<Handshake>> = coroutineScope {
    ServerSocket(0, 1, InetAddress.getByName(HOST)).use { server ->
        server.soTimeout = WAIT_MILLIS
        val seen = async(dispatcher) {
            answers.map { answer -> server.accept().use { socket -> met(socket, answer) } }
        }
        val value = block(server.localPort)
        value to seen.await()
    }
}

internal suspend fun <T> closeCodeAfterMessage(
    sent: ByteArray,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend (Int) -> T,
): Pair<T, Int> = coroutineScope {
    ServerSocket(0, 1, InetAddress.getByName(HOST)).use { server ->
        server.soTimeout = WAIT_MILLIS
        val code = async(dispatcher) { server.accept().use { socket -> closeCodeOf(socket, sent) } }
        val value = block(server.localPort)
        value to code.await()
    }
}

private fun closeCodeOf(socket: Socket, sent: ByteArray): Int {
    socket.soTimeout = WAIT_MILLIS
    return DataInputStream(socket.getInputStream()).use { input ->
        val output = socket.getOutputStream()
        output.write(switched()(headersOf(input)).encodeToByteArray())
        check(frameOf(input).second.isNotEmpty())
        output.write(sent)
        val close = generateSequence { frameOf(input) }.first { [kind, _] -> kind == CLOSE }
        ByteBuffer.wrap(close.second).short.toInt()
    }
}

private fun frameOf(input: DataInputStream): Pair<Int, ByteArray> = input.readUnsignedByte() to contentOf(input)

private fun contentOf(input: DataInputStream): ByteArray {
    val length = input.readUnsignedByte() and LENGTH_BITS
    val mask = input.readNBytes(Int.SIZE_BYTES)
    val masked = input.readNBytes(length)
    return ByteArray(length) { index -> masked[index] xor mask[index % Int.SIZE_BYTES] }
}

private fun met(socket: Socket, answer: (Map<String, String>) -> String?): Handshake {
    socket.soTimeout = WAIT_MILLIS
    val input = socket.getInputStream()
    val headers = headersOf(input)
    val text = answer(headers).orEmpty()
    val isSwitched = " 101 " in text
    val isWritten = runCatching {
        val close = normalClose.takeIf { isSwitched } ?: byteArrayOf()
        socket.getOutputStream().write(text.encodeToByteArray() + close)
    }.isSuccess
    val isRefused = text.isNotEmpty() && !isSwitched
    return Handshake(headers, isClosed = !isWritten || isRefused || isEnded(input))
}

private fun headersOf(input: InputStream): Map<String, String> {
    val lines = generateSequence { lineOf(input) }.takeWhile { line -> line.isNotEmpty() }
    val fields = lines.drop(1)
    return fields.associate { line -> line.substringBefore(':').lowercase() to line.substringAfter(':').trim() }
}

private fun lineOf(input: InputStream): String {
    val codes = generateSequence { input.read() }.takeWhile { code -> code != '\n'.code && code != END }
    return codes.joinToString(separator = "") { code -> code.toChar().toString() }.trimEnd('\r')
}

private fun isEnded(input: InputStream): Boolean {
    val reads = generateSequence { runCatching { input.read() } }
    val last = reads.first { read -> read.getOrDefault(END) == END }
    return last.exceptionOrNull() !is SocketTimeoutException
}
