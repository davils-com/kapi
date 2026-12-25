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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.apiClient
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.core.destination.destinationPolicy
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.GZIPOutputStream
import kotlin.time.Duration.Companion.seconds
import io.ktor.client.engine.cio.CIO as ClientEngine

private const val HOST: String = "127.0.0.1"

private const val STORE: String = "/store"

private const val FILES: String = "/files"

private const val REPEATS: Int = 100

private const val REQUESTS: Int = 4

private val content: String = "the content of a file ".repeat(REPEATS)

private fun gzipped(text: String): ByteArray {
    val out = ByteArrayOutputStream()
    GZIPOutputStream(out).use { zip -> zip.write(text.encodeToByteArray()) }
    return out.toByteArray()
}

private suspend fun <T> serving(routes: Route.() -> Unit, block: suspend (String) -> T): T {
    val server = embeddedServer(CIO, port = 0, host = HOST) {
        install(Kapi)
        routing { routes() }
    }
    server.startSuspend(wait = false)
    try {
        val connectors = server.engine.resolvedConnectors()
        return block("http://$HOST:${connectors.first().port}")
    } finally {
        withContext(NonCancellable) { server.stopSuspend(gracePeriodMillis = 0L, timeoutMillis = 0L) }
    }
}

private fun clientOf(http: HttpClient, base: String): ApiClient = apiClient(http) {
    baseUrl = base
    destinations = destinationPolicy {
        schemes = setOf("http")
        hosts = setOf(HOST)
    }
}

private fun forwarding(client: ApiClient): Operation =
    Operation(name = "forward", method = "POST", path = FILES) { request ->
        val input = request.input()
        val upload = input.upload(isRequired = true)
        val exchange = upload?.let { found ->
            val chunks = channelFlow { found.read { chunk -> send(chunk) } }
            client.execute(
                apiCall(operation = "store", method = "PUT") {
                    path(STORE)
                    upload(contentType = MediaType.OctetStream, chunks = chunks, length = found.length)
                },
            )
        }
        exchange.shouldBeInstanceOf<Exchange.Answered>().status shouldBe HttpStatus.OK
        reply(HttpStatus.OK)
    }

class ForwardedUploadTest : FunSpec({
    test("an upload that a service hands on arrives whole and as one request, compressed or not").config(
        timeout = 20.seconds,
    ) {
        val stored = CopyOnWriteArrayList<String>()
        val storing: Route.() -> Unit = {
            put(STORE) {
                stored += call.receiveText()
                call.respondText("stored")
            }
        }

        HttpClient(ClientEngine) { followRedirects = false }.use { http ->
            serving(storing) { backend ->
                serving({ operation(forwarding(clientOf(http, backend))) }) { service ->
                    val sent = listOf(gzipped(content) to "gzip", content.encodeToByteArray() to "identity")
                    val statuses = (sent + sent).map { [bytes, coding] ->
                        val response = http.post(service + FILES) {
                            contentType(ContentType.Application.OctetStream)
                            header(key = HttpHeaders.ContentEncoding, value = coding)
                            setBody(bytes)
                        }
                        response.status.value
                    }

                    statuses shouldBe List(REQUESTS) { HttpStatus.OK }
                }
            }
        }

        stored.toList() shouldBe List(REQUESTS) { content }
    }
})
