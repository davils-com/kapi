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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.client.connection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered
import java.nio.channels.Channels
import java.nio.channels.Pipe

internal class Pipes(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val serve: suspend (Source, Sink) -> Unit,
) : ServerLine {
    private val asked: Pipe = Pipe.open()

    private val answered: Pipe = Pipe.open()

    private val turn: Mutex = Mutex()

    override suspend fun open(receiver: LineReceiver): RemoteFailure? {
        scope.launch(dispatcher) { serve() }
        scope.launch(dispatcher) { relay(receiver) }
        return null
    }

    override suspend fun send(message: String): RemoteFailure? {
        val bytes = "$message\n".encodeToByteArray()
        turn.withLock {
            withContext(dispatcher) { Channels.newOutputStream(asked.sink()).write(bytes) }
        }
        return null
    }

    override suspend fun close() {
        withContext(dispatcher) { asked.sink().close() }
    }

    private suspend fun serve() {
        sourceOf(asked).use { source ->
            sinkOf(answered).use { sink -> serve(source, sink) }
        }
    }

    private suspend fun relay(receiver: LineReceiver) {
        val input = Channels.newInputStream(answered.source())
        input.bufferedReader().use { reader ->
            generateSequence(reader::readLine).forEach { line -> receiver.receive(line) }
        }
        receiver.ended()
    }

    private companion object {
        private fun sourceOf(pipe: Pipe): Source {
            val input = Channels.newInputStream(pipe.source())
            return input.asSource().buffered()
        }

        private fun sinkOf(pipe: Pipe): Sink {
            val output = Channels.newOutputStream(pipe.sink())
            return output.asSink().buffered()
        }
    }
}

internal suspend fun piped(
    serve: suspend (Source, Sink) -> Unit,
    configure: ConnectionSettingsBuilder.() -> Unit,
    block: suspend (Connection) -> Unit,
) {
    coroutineScope {
        val connection = connection(Pipes(scope = this, serve = serve), SERVER, configure)
        try {
            block(connection)
        } finally {
            withContext(NonCancellable) { connection.close() }
        }
    }
}
