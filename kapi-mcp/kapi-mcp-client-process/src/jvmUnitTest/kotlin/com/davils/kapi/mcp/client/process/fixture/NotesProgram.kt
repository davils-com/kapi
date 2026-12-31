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

package com.davils.kapi.mcp.client.process.fixture

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.mcp.server.line.LineServer
import com.davils.kapi.mcp.server.line.lineServer
import com.davils.kapi.mcp.server.serverProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.concurrent.thread

internal const val NOTE_VARIABLE: String = "NOTE"

private const val SCHEMA: String = """{"type":"object","properties":{"text":{"type":"string"}}}"""

fun main() {
    val ended = CompletableDeferred<Unit>()
    val catalog = catalog(jsonSchemas())
    val _ = catalog.add(notes(ended))
    System.err.println("ready")
    val server = lineServer(catalog, serverProfile(name = NAME, version = "1.0"))
    val _ = thread(isDaemon = true) {
        runBlocking { serve(server) }
        ended.complete(Unit)
    }
    runBlocking { ended.await() }
    System.err.println("bye")
}

private suspend fun serve(server: LineServer) {
    System.`in`.asSource().use { input ->
        System.out.asSink().use { output -> serve(server = server, input = input, output = output) }
    }
}

private suspend fun serve(server: LineServer, input: RawSource, output: RawSink) {
    input.buffered().use { source ->
        output.buffered().use { sink -> server.serve(source, sink) }
    }
}

private fun notes(ended: CompletableDeferred<Unit>): Contribution = contribution("p") {
    tool("say") {
        input = Json.parseToJsonElement(SCHEMA).jsonObject
        hints { isReadOnly = true }
        handle { call ->
            val text = call.arguments.getValue("text")
            ToolResult.text(text.jsonPrimitive.content + System.getenv(NOTE_VARIABLE).orEmpty())
        }
    }
    tool("fall") {
        hints { isReadOnly = true }
        handle { _ ->
            ended.complete(Unit)
            awaitCancellation()
        }
    }
}
