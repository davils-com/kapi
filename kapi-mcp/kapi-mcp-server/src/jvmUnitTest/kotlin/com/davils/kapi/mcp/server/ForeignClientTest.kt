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

package com.davils.kapi.mcp.server

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.endpoint.endpoint
import com.davils.kapi.mcp.server.fixture.COUNT
import com.davils.kapi.mcp.server.fixture.DELETE
import com.davils.kapi.mcp.server.fixture.GREET
import com.davils.kapi.mcp.server.fixture.NOTE
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.mcp.server.line.lineServer
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.mount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.sse.SSE
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.ClientOptions
import io.modelcontextprotocol.kotlin.sdk.client.StdioClientTransport
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.client.VersionNegotiationMode
import io.modelcontextprotocol.kotlin.sdk.shared.RequestOptions
import io.modelcontextprotocol.kotlin.sdk.shared.Transport
import io.modelcontextprotocol.kotlin.sdk.types.GetPromptRequest
import io.modelcontextprotocol.kotlin.sdk.types.GetPromptRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ReadResourceRequest
import io.modelcontextprotocol.kotlin.sdk.types.ReadResourceRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.TextResourceContents
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered
import kotlinx.serialization.json.jsonPrimitive
import java.nio.channels.Channels
import java.nio.channels.Pipe
import io.ktor.server.cio.CIO as Host

private const val MACHINE: String = "127.0.0.1"

private const val SAY: String = "p_say"

private const val STATELESS: String = "2026-07-28"

private val modes: Map<VersionNegotiationMode, String> = mapOf(
    VersionNegotiationMode.Auto to STATELESS,
    VersionNegotiationMode.Pin(STATELESS) to STATELESS,
    VersionNegotiationMode.Legacy to "2025-11-25",
)

private fun offered(): Catalog {
    val saying = contribution("p") {
        tool("say") {
            input = objectOf("""{"type":"object","properties":{"text":{"type":"string"}}}""")
            hints { isReadOnly = true }
            handle { call ->
                val text = call.arguments.getValue("text")
                ToolResult.text(text.jsonPrimitive.content)
            }
        }
    }
    return catalogOf(toolsOf(), saying)
}

private suspend fun exercise(transport: Transport, mode: VersionNegotiationMode, version: String) {
    val client = Client(Implementation(name = "foreign", version = "1"), ClientOptions(versionNegotiation = mode))
    try {
        client.connect(transport)
        exercise(client, version)
    } finally {
        withContext(NonCancellable) { client.close() }
    }
}

private suspend fun exercise(client: Client, version: String) {
    client.protocolVersion shouldBe version
    client.serverInstructions.orEmpty() shouldContain "Notes are short."
    client.listTools().tools.map { tool -> tool.name } shouldContain SAY
    val echoed = client.callTool(SAY, mapOf("text" to "Köln"))
    (echoed.content.single() as TextContent).text shouldBe "Köln"
    client.callTool(DELETE, emptyMap()).isError shouldBe true

    val reports = mutableListOf<Double>()
    val counted = client.callTool(COUNT, emptyMap(), options = RequestOptions(onProgress = { reports += it.progress }))
    counted.structuredContent shouldBe objectOf("""{"done":2}""")
    reports shouldBe listOf(1.0, 2.0)

    client.listResources().resources.map { resource -> resource.uri } shouldContain NOTE
    val read = client.readResource(ReadResourceRequest(ReadResourceRequestParams(NOTE)))
    (read.contents.single() as TextResourceContents).text shouldBe "Buy milk"
    val rendered = client.getPrompt(GetPromptRequest(GetPromptRequestParams(GREET, mapOf("name" to "Ada"))))
    (rendered.messages.single().content as TextContent).text shouldBe "Hello Ada"
}

private suspend fun serve(asked: Pipe, answered: Pipe) {
    sourceOf(asked).use { input ->
        sinkOf(answered).use { output -> lineServer(offered(), profile).serve(input, output) }
    }
}

private suspend fun piped(
    mode: VersionNegotiationMode,
    version: String,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    val asked = Pipe.open()
    val answered = Pipe.open()
    coroutineScope {
        launch(dispatcher) { serve(asked, answered) }
        sourceOf(answered).use { input ->
            sinkOf(asked).use { output ->
                exercise(transport = StdioClientTransport(input, output), mode = mode, version = version)
            }
        }
    }
}

private fun sourceOf(pipe: Pipe): Source {
    val input = Channels.newInputStream(pipe.source())
    return input.asSource().buffered()
}

private fun sinkOf(pipe: Pipe): Sink {
    val output = Channels.newOutputStream(pipe.sink())
    return output.asSink().buffered()
}

class ForeignClientTest : FunSpec({
    test("a client that is not of kapi reaches the endpoint, whichever version it speaks") {
        val served = endpoint(offered(), profile)
        val host = embeddedServer(Host, port = 0, host = MACHINE) {
            install(Kapi)
            routing { mount(served) }
        }
        try {
            host.startSuspend(wait = false)
            val connector = host.engine.resolvedConnectors().single()
            HttpClient(CIO) { install(SSE) }.use { http ->
                modes.forEach { [mode, version] ->
                    val transport = StreamableHttpClientTransport(http, "http://$MACHINE:${connector.port}/mcp")
                    exercise(transport = transport, mode = mode, version = version)
                }
            }
        } finally {
            withContext(NonCancellable) {
                served.close()
                host.stopSuspend(gracePeriodMillis = 0, timeoutMillis = 0)
            }
        }
    }

    test("a client that is not of kapi reaches the server over a line, whichever version it speaks") {
        modes.forEach { [mode, version] -> piped(mode, version) }
    }
})
