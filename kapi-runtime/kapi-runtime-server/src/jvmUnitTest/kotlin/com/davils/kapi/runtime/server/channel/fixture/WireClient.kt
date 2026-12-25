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
package com.davils.kapi.runtime.server.channel.fixture

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.Closeable
import java.io.DataInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

private const val CRLF: String = "\r\n"

private const val WAIT_MILLIS: Int = 5_000

private const val SMALL_BUFFER: Int = 16_384

private const val FINAL_TEXT: Int = 0x81

private const val LENGTH_MARK: Int = 126

private const val LENGTH_BITS: Int = 0x7F

private const val MASKED: Int = 0x80

private const val BYTE_BITS: Int = 8

private const val MASK_BYTES: Int = 4

internal class WireClient(
    port: Int,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {
    private val socket: Socket = Socket()

    init {
        socket.receiveBufferSize = SMALL_BUFFER
        socket.sendBufferSize = SMALL_BUFFER
        socket.soTimeout = WAIT_MILLIS
        socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port))
    }

    private val input = DataInputStream(socket.getInputStream())

    private val output = socket.getOutputStream()

    suspend fun opened(path: String): String = onIo {
        val request = listOf(
            "GET $path HTTP/1.1",
            "Host: localhost",
            "Upgrade: websocket",
            "Connection: Upgrade",
            "Sec-WebSocket-Version: 13",
            "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
            "",
            "",
        )
        output.write(request.joinToString(CRLF).encodeToByteArray())
        val status = line()
        while (line().isNotEmpty()) output.flush()
        status
    }

    suspend fun send(text: String) = onIo {
        val data = text.encodeToByteArray()
        val header = byteArrayOf(
            FINAL_TEXT.toByte(),
            (MASKED or LENGTH_MARK).toByte(),
            (data.size shr BYTE_BITS).toByte(),
            data.size.toByte(),
        )
        output.write(header + ByteArray(MASK_BYTES) + data)
    }

    suspend fun read(): ByteArray = onIo {
        input.readByte()
        val mark = input.readByte().toInt() and LENGTH_BITS
        val isLong = mark == LENGTH_MARK
        input.readNBytes(lengthOf(isLong) ?: mark)
    }

    suspend fun rest(): Int = onIo { runCatching { input.readAllBytes().size }.getOrDefault(-1) }

    override fun close() {
        socket.close()
    }

    private fun lengthOf(isLong: Boolean): Int? {
        if (!isLong) return null
        return input.readUnsignedShort()
    }

    private fun line(): String {
        val codes = generateSequence { input.read() }.takeWhile { code -> code != '\n'.code && code >= 0 }
        return codes.joinToString(separator = "") { code -> code.toChar().toString() }.trimEnd('\r')
    }

    private suspend fun <T> onIo(block: () -> T): T = runInterruptible(dispatcher) { block() }
}
