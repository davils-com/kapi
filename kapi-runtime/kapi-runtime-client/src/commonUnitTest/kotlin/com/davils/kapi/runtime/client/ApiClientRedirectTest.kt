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
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.BASE
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.ok
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.pipeline.CallPhase
import com.davils.kapi.runtime.client.redirect.redirectPolicy
import com.davils.kapi.runtime.core.destination.DestinationRefusal
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString

private const val OTHER: String = "https://cdn.example.org/files/1"

private const val HTTP: String = "http"

private const val FOUND: Int = 302

private const val BEARER: String = "bearer"

private const val API_KEY: String = "X-Api-Key"

private const val TENANT: String = "X-Tenant-Secret"

private const val SIGNATURE: String = "X-Signature"

private const val TRACE: String = "X-Trace"

private const val LANGUAGE: String = "Accept-Language"

private const val PERMANENT: Int = 308

private const val SEE_OTHER: Int = 303

private const val TEMPORARY: Int = 307

private const val HOPS: Int = 2

private const val MOVED: String = "/v1/moved"

private const val EMPTY: String = "{}"

private const val START: String = "$BASE/pets"

private val secured: Call = apiCall(operation = "addPet", method = "POST") {
    path("/pets")
    body(MediaType.Json, EMPTY.encodeToByteString())
    security(listOf(SecurityUse(BEARER, CredentialPlacement.Bearer)))
}

private val named: Set<String> =
    setOf(HttpHeaders.Authorization, API_KEY, TENANT, TRACE, LANGUAGE, SIGNATURE)

private fun namesOf(request: HttpRequestData): Set<String> = named.filter { name -> name in request.headers }.toSet()

private fun MockRequestHandleScope.redirect(status: Int, location: String): HttpResponseData = respond(
    content = "",
    status = HttpStatusCode.fromValue(status),
    headers = headersOf(name = HttpHeaders.Location, value = location),
)

private fun following(answer: suspend MockRequestHandleScope.(String) -> HttpResponseData): Exchanges = Exchanges(
    configure = {
        redirects = redirectPolicy { maxHops = HOPS }
        credentials = credentials { scheme(BEARER) { Secret("t1") } }
    },
) { request -> answer(request.url.toString()) }

class ApiClientRedirectTest : FunSpec({
    context("a redirect without a redirect policy") {
        test("is the answer of the call") {
            val exchanges = Exchanges { redirect(FOUND, "/elsewhere") }

            exchanges.execute(pets).shouldBeInstanceOf<Exchange.Answered>().status shouldBe FOUND
            exchanges.requests.size shouldBe 1
        }
    }

    context("a redirect the client follows") {
        test("keeps the method, the content and the credentials on its own origin with 307") {
            val exchanges = following { url -> redirect(TEMPORARY, MOVED).takeIf { url == START } ?: ok(EMPTY) }

            exchanges.withClient { client -> client.execute(secured) }.shouldBeInstanceOf<Exchange.Answered>()
            val moved = exchanges.requests.last()

            moved.url.toString() shouldBe "https://api.example.com/v1/moved"
            moved.method.value shouldBe "POST"
            moved.body.toByteArray().decodeToString() shouldBe EMPTY
            moved.headers[HttpHeaders.Authorization] shouldBe "Bearer t1"
        }

        test("turns into GET without content with 303, and with 302 for a POST") {
            listOf(SEE_OTHER, FOUND).forEach { status ->
                val exchanges = following { url -> redirect(status, "/v1/result").takeIf { url == START } ?: ok(EMPTY) }

                exchanges.execute(secured)
                val moved = exchanges.requests.last()

                moved.method.value shouldBe "GET"
                moved.body.toByteArray().size shouldBe 0
            }
        }

        test("goes to another origin without the credentials") {
            val exchanges = following { url -> redirect(FOUND, OTHER).takeIf { url == START } ?: ok(EMPTY) }

            exchanges.withClient { client -> client.execute(pets.change { security(secured.security.first()) }) }
            val moved = exchanges.requests.last()

            moved.url.toString() shouldBe OTHER
            moved.headers[HttpHeaders.Authorization] shouldBe null
        }

        test("goes to another origin without a key the scheme places in a header of its own") {
            val exchanges = following { url -> redirect(FOUND, OTHER).takeIf { url == START } ?: ok(EMPTY) }
            val keyed = SecurityUse(BEARER, CredentialPlacement.Header(API_KEY))

            exchanges.withClient { client -> client.execute(pets.change { security(listOf(keyed)) }) }
            val [first, moved] = exchanges.requests

            first.headers[API_KEY] shouldBe "t1"
            moved.url.toString() shouldBe OTHER
            moved.headers[API_KEY] shouldBe null
        }

        listOf(FOUND, SEE_OTHER, TEMPORARY, PERMANENT).forEach { status ->
            test("goes to another origin without a sensitive field with $status, whoever set it") {
                val exchanges = Exchanges(configure = {
                    redirects = redirectPolicy { crossOriginHeaders = setOf(TRACE, API_KEY, TENANT) }
                    sensitiveHeaders = setOf("x-tenant-secret")
                    intercept(CallPhase.Send, "keys") { trip ->
                        val changed = trip.call.change {
                            header(name = API_KEY, value = "k1")
                            header(name = TRACE, value = "t")
                            header(name = SIGNATURE, value = "s")
                        }
                        trip.withCall(changed)
                    }
                }) { request -> redirect(status, OTHER).takeIf { request.url.toString() == START } ?: ok(EMPTY) }
                val call = pets.change {
                    header(name = TENANT, value = "secret")
                    header(name = LANGUAGE, value = "de")
                }

                exchanges.execute(call)
                val [first, moved] = exchanges.requests.map(::namesOf)

                first shouldBe setOf(TENANT, LANGUAGE, API_KEY, TRACE, SIGNATURE)
                moved shouldBe setOf(LANGUAGE, TRACE)
            }
        }

        test("keeps the fields of interceptors and the sensitive ones on its own origin") {
            val exchanges = Exchanges(configure = {
                redirects = redirectPolicy()
                intercept(CallPhase.Prepare, "keys") { trip ->
                    trip.withCall(trip.call.change { header(name = API_KEY, value = "k1") })
                }
            }) { request -> redirect(TEMPORARY, MOVED).takeIf { request.url.toString() == START } ?: ok(EMPTY) }

            exchanges.execute(pets.change { header(name = HttpHeaders.Authorization, value = "Basic x") })

            namesOf(exchanges.requests.last()) shouldBe setOf(HttpHeaders.Authorization, API_KEY)
        }

        test("hands the redirect back when the policy keeps calls on their origin") {
            val exchanges = Exchanges(configure = { redirects = redirectPolicy { isCrossOriginAllowed = false } }) {
                redirect(FOUND, OTHER)
            }

            exchanges.execute(pets).shouldBeInstanceOf<Exchange.Answered>().status shouldBe FOUND
            exchanges.requests.size shouldBe 1
        }

        test("is refused when a hop leaves the destination policy") {
            val exchanges = following { _ -> redirect(FOUND, "https://169.254.169.254/latest/meta-data") }

            exchanges.execute(pets) shouldBe
                Exchange.Failed(CallFailure.DestinationRefused(DestinationRefusal.NotPublic))
        }

        test("fails after more hops than the policy follows") {
            val exchanges = following { url -> redirect(FOUND, "$url/again") }

            exchanges.execute(pets) shouldBe Exchange.Failed(CallFailure.TooManyRedirects(HOPS))
            exchanges.requests.size shouldBe HOPS + 1
        }

        test("is not followed for a streamed upload that keeps its method, and a location that is no URL is refused") {
            val upload = apiCall(operation = "build", method = "PUT") {
                path("/pets")
                upload(MediaType.OctetStream, flowOf("x".encodeToByteString()))
            }
            val kept = following { _ -> redirect(TEMPORARY, MOVED) }
            val broken = following { _ -> redirect(FOUND, "$HTTP://[") }

            kept.execute(upload).shouldBeInstanceOf<Exchange.Answered>().status shouldBe TEMPORARY
            broken.execute(pets) shouldBe Exchange.Failed(CallFailure.DestinationRefused(DestinationRefusal.Url))
        }

        test("hands a redirect without a location back") {
            val exchanges = following { _ -> respond(content = "", status = HttpStatusCode.Found) }

            exchanges.execute(pets).shouldBeInstanceOf<Exchange.Answered>().status shouldBe FOUND
        }
    }
})
