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

package com.davils.kapi.runtime.client.stream

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.ClientSettingsBuilder
import com.davils.kapi.runtime.client.apiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.BASE
import com.davils.kapi.runtime.client.fixture.Note
import com.davils.kapi.runtime.client.fixture.SignIn
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.fixture.unauthorized
import com.davils.kapi.runtime.client.pipeline.CallPhase
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlin.time.Duration.Companion.milliseconds
import io.ktor.http.headersOf as fieldsOf

private const val BEARER: String = "bearer"

private const val TOKEN: String = "synthetic-token"

private const val LOGIN: String = "login"

private const val SLOW: String = "slow"

private const val STALE: String = "stale-token"

private const val EVENT_STREAM: String = "text/event-stream"

private val signIn: Call = apiCall(operation = "signIn", method = "POST") { path("/$LOGIN") }

private val watch: Call = pets.change { security(listOf(SecurityUse(BEARER, CredentialPlacement.Bearer))) }

private fun contentOf(exchange: Exchange): String? {
    val answered = exchange as? Exchange.Answered
    return answered?.run { content.decodeToString() }
}

private fun MockRequestHandleScope.watched(token: String?): HttpResponseData {
    if (token != "Bearer $TOKEN") return unauthorized()
    val headers = fieldsOf(name = HttpHeaders.ContentType, value = EVENT_STREAM)
    return respond(content = "data: 1\n\n", headers = headers)
}

private suspend fun MockRequestHandleScope.answered(request: HttpRequestData): HttpResponseData {
    val url = request.url.toString()
    val path = url.substringAfterLast('/')
    if (path == SLOW) awaitCancellation()
    return respond(TOKEN).takeIf { path == LOGIN } ?: watched(request.headers[HttpHeaders.Authorization])
}

private suspend fun <T> withClients(
    configure: ClientSettingsBuilder.(ApiClient) -> Unit,
    block: suspend (ApiClient, ApiClient) -> T,
): T = HttpClient(MockEngine { request -> answered(request) }) { followRedirects = false }.use { http ->
    val login = apiClient(http) {
        baseUrl = BASE
        isDefaultResilience = false
    }
    val api = apiClient(http) {
        baseUrl = BASE
        credentials = credentials { scheme(BEARER) { Secret(TOKEN) } }
        configure(login)
    }
    block(api, login)
}

private suspend fun signedIn(held: String?, stream: (ApiClient) -> Flow<StreamEvent<Any>>): List<StreamEvent<Any>> =
    withClients(configure = { login ->
        val source = SignIn(held) { contentOf(login.execute(signIn)) }
        credentials = credentials { scheme(BEARER, source) }
    }) { api, _ -> stream(api).toList() }

private suspend fun intercepted(nested: Call, stream: (ApiClient) -> Flow<StreamEvent<Any>>): Exchange {
    val seen = CompletableDeferred<Exchange>()
    val events = withClients(configure = { login ->
        intercept(CallPhase.Prepare, LOGIN) { trip ->
            seen.complete(login.execute(nested))
            trip
        }
    }) { api, _ -> stream(api).toList() }
    events.last() shouldBe opened
    return seen.await()
}

private val streams: Map<String, (ApiClient) -> Flow<StreamEvent<Any>>> = mapOf(
    "bytes" to { client -> client.bytes(watch) },
    "lines" to { client -> client.lines(watch) },
    "records" to { client -> client.records(Note.serializer(), watch) },
    "events" to { client -> client.events(watch) },
)

private val opened: StreamEvent.Ended = StreamEvent.Ended(
    Exchange.Answered(
        status = HttpStatusCode.OK.value,
        headers = headersOf(mapOf(HttpHeaders.ContentType to listOf(EVENT_STREAM))),
        content = ByteString(),
    ),
)

class NestedCallTest : FunSpec({
    streams.forEach { [name, stream] ->
        test("$name hold only their own content when a source signs in, also after a 401") {
            val outside = signedIn(TOKEN, stream)

            outside.first() shouldNotBe opened
            outside.last() shouldBe opened
            signedIn(null, stream) shouldBe outside
            signedIn(STALE, stream) shouldBe outside
        }

        test("$name leave a call of an interceptor its answer and its time") {
            val slow = signIn.change {
                path("/$SLOW")
                timeout(request = 20.milliseconds)
            }

            contentOf(intercepted(signIn, stream)) shouldBe TOKEN
            intercepted(slow, stream) shouldBe Exchange.Failed(CallFailure.TimedOut)
        }
    }

    test("a call inside of opened has its own answer, and opened runs once") {
        val seen = mutableListOf<String?>()
        val events = withClients(configure = { _ -> }) { api, login ->
            api.bytes(watch) { _ -> seen += contentOf(login.execute(signIn)) }.toList()
        }

        seen shouldBe listOf(TOKEN)
        events shouldBe signedIn(TOKEN) { client -> client.bytes(watch) }
    }
})
