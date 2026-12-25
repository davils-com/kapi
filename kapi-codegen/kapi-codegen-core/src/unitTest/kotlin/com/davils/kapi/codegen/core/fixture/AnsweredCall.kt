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

package com.davils.kapi.codegen.core.fixture

import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.apiClient
import com.davils.kapi.runtime.core.destination.destinationPolicy
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.http.ContentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import io.ktor.client.engine.cio.CIO as ClientEngine

private const val HOST: String = "127.0.0.1"

private const val CLIENT: String = "com.example.petstore.client.PetstoreDefaultClient"

internal object AnsweredCall {
    suspend fun results(lines: List<String>, answers: List<String>, operation: String = "listPets"): List<String> {
        val generated = clientGenerationOf(lines).shouldBeInstanceOf<Generation.Generated>()
        return KotlinCompilation.loaded(generated.files) { loader ->
            answers.map { answer -> answered(answer) { client -> call(loader, client, operation) } }
        }
    }

    private suspend fun call(loader: ClassLoader, client: ApiClient, operation: String): String {
        val type = loader.loadClass(CLIENT)
        val generated = type.getConstructor(ApiClient::class.java).newInstance(client)
        val function = type.getMethod(operation, Continuation::class.java)
        val result: Any = suspendCoroutineUninterceptedOrReturn { continuation ->
            function.invoke(generated, continuation)
        }
        return result.toString()
    }

    private suspend fun answered(answer: String, block: suspend (ApiClient) -> String): String {
        val server = embeddedServer(CIO, port = 0, host = HOST) {
            routing { get("/pets") { call.respondText(answer, ContentType.Application.Json) } }
        }
        server.startSuspend(wait = false)
        try {
            val connectors = server.engine.resolvedConnectors()
            val base = "http://$HOST:" + connectors.first().port
            return HttpClient(ClientEngine) { followRedirects = false }.use { http -> block(clientOf(http, base)) }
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
}
