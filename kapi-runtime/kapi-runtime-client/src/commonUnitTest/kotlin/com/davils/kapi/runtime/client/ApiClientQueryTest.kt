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
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.BASE
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.ok
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.page.linkPages
import com.davils.kapi.runtime.client.redirect.redirectPolicy
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList

private const val MANY: Int = 1_001

private const val KEY: String = "key"

private const val FILES: String = "https://files.example.com/files"

private const val MIXED: String = "b=2&A=1&&c&a=3&b=1&sig=x"

private val manyIds: Call = pets.change {
    repeat(MANY) { id -> query(name = "id", value = "$id") }
    query(name = "tenant", value = "t1")
    security(listOf(SecurityUse(KEY, CredentialPlacement.Query("api_key"))))
}

private val manyText: String = List(MANY) { id -> "id=$id" }.joinToString("&")

private fun queriesOf(exchanges: Exchanges): List<String> = exchanges.requests.map { request ->
    val url = request.url.toString()
    url.substringAfter('?', "")
}

private suspend fun sentQuery(call: Call): String {
    val exchanges = Exchanges()
    exchanges.execute(call)
    return queriesOf(exchanges).single()
}

private fun delivered(url: String): Call = apiCall(operation = "readFile", method = "GET") { destination(url) }

class ApiClientQueryTest : FunSpec({
    context("the query of a call") {
        test("carries every parameter and the key of a credential, however many there are") {
            val exchanges = Exchanges(configure = { credentials = credentials { scheme(KEY) { Secret("k1") } } })

            exchanges.execute(manyIds)

            queriesOf(exchanges) shouldBe listOf("$manyText&tenant=t1&api_key=k1")
        }

        test("keeps names that differ in case apart, and every parameter in its place") {
            val call = pets.change {
                query(name = "id", value = "1")
                query(name = "x", value = "2")
                query(name = "ID", value = "3")
                query(name = "id", value = "")
            }

            sentQuery(call) shouldBe "id=1&x=2&ID=3&id="
        }

        test("keeps the reserved characters of a parameter that allows them, and what is encoded already") {
            val open = ParameterFormat(
                name = "q",
                style = ParameterStyle.Form,
                isExploded = false,
                isReservedAllowed = true,
            )
            val closed = ParameterFormat(name = "q", style = ParameterStyle.Form, isExploded = false)
            val value = ParameterValue.Text("a/b?c:d@e%2Ff&g=h")
            val call = pets.change { query(open, value) }

            call.query.single().value shouldBe "a/b?c:d@e%2Ff&g=h"
            sentQuery(call) shouldBe "q=a/b?c:d@e%2Ff%26g%3Dh"
            sentQuery(call.change { query(name = "r", value = "/") }) shouldBe "q=a/b?c:d@e%2Ff%26g%3Dh&r=%2F"
            sentQuery(pets.change { query(closed, value) }) shouldBe "q=a%2Fb%3Fc%3Ad%40e%252Ff%26g%3Dh"
            call shouldNotBe pets.change { query(closed, value) }
        }

        test("follows a query string and never ends early") {
            val call = pets.change {
                queryString("""{"a":1}""")
                query(name = "a&b", value = "c=d#e f")
            }

            sentQuery(call) shouldBe "%7B%22a%22%3A1%7D&a%26b=c%3Dd%23e+f"
        }
    }

    context("the query of a destination") {
        test("goes out as it was written, before the parameters of the call") {
            sentQuery(delivered("$FILES?$MIXED")) shouldBe MIXED
            sentQuery(delivered("$FILES?$MIXED#top").change { query(name = "B", value = "4") }) shouldBe "$MIXED&B=4"
            sentQuery(delivered("$FILES?$manyText&sig=x")) shouldBe "$manyText&sig=x"
        }
    }

    context("the query a server names") {
        test("is sent as it is after a redirect") {
            val exchanges = Exchanges(configure = { redirects = redirectPolicy() }) { request ->
                val location = headersOf(name = HttpHeaders.Location, value = "/v1/moved?$MIXED&$manyText")
                val moved = respond(content = "", status = HttpStatusCode.Found, headers = location)
                moved.takeIf { request.url.toString() == "$BASE/pets" } ?: ok("[]")
            }

            exchanges.execute(pets)

            exchanges.urls.last() shouldBe "$BASE/moved?$MIXED&$manyText"
        }

        test("is sent as it is for the next page") {
            val exchanges = Exchanges { request ->
                val link = headersOf(name = HttpHeaders.Link, value = """<?$MIXED>; rel="next"""")
                ok("[]").takeIf { request.url.toString().endsWith(MIXED) }
                    ?: respond(content = "[]", status = HttpStatusCode.OK, headers = link)
            }

            val pages: List<Exchange> = exchanges.withClient { client -> client.linkPages(pets).toList() }

            pages.size shouldBe 2
            exchanges.urls.last() shouldBe "$BASE/pets?$MIXED"
        }
    }
})
