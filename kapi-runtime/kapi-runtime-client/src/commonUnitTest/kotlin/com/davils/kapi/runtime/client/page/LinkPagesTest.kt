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

package com.davils.kapi.runtime.client.page

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.BASE
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.pipeline.CallPhase
import com.davils.kapi.runtime.client.redirect.redirectPolicy
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList

private const val PAGES: Int = 3

private const val PETS: String = "$BASE/pets"

private const val ELSEWHERE: String = "https://other.example.org/export/1"

private fun linked(vararg links: String) = Exchanges { request ->
    val page = request.url.parameters["page"]?.toInt() ?: 1
    val next = links.map { link -> link.replace(oldValue = "{next}", newValue = "${page + 1}") }
    val headers = headersOf(HttpHeaders.Link to next).takeIf { next.isNotEmpty() } ?: headersOf()
    respond(content = "[$page]", status = HttpStatusCode.OK, headers = headers)
}

private fun answering(status: HttpStatusCode, link: String) = Exchanges {
    respond(content = "", status = status, headers = headersOf(name = HttpHeaders.Link, value = link))
}

private fun redirected(target: String, linkOf: (String) -> String?) = Exchanges(configure = {
    redirects = redirectPolicy()
    intercept(CallPhase.Receive, "copy") { trip ->
        val answered = trip.exchange.shouldBeInstanceOf<Exchange.Answered>()
        val copy = Exchange.Answered(answered.status, answered.headers, answered.content)
        trip.withExchange(copy)
    }
}) { request ->
    val url = request.url.toString()
    val link = linkOf(url)?.let { found -> headersOf(name = HttpHeaders.Link, value = found) }
    val location = headersOf(name = HttpHeaders.Location, value = target)
    val moved = respond(content = "", status = HttpStatusCode.Found, headers = location)
    moved.takeIf { url == PETS } ?: respond(content = "[]", headers = link ?: headersOf())
}

private suspend fun pagesOf(exchanges: Exchanges, maxPages: Int = PAGES): List<Exchange> =
    exchanges.withClient { client: ApiClient -> client.linkPages(pets, maxPages = maxPages).toList() }

class LinkPagesTest : FunSpec({
    context("pages linked by rel=next") {
        test("follow the link of each page, resolved against its URL, with the query of the link") {
            val exchanges = linked("""<?page={next}>; rel="next"""")
            val first = pets.change { query(name = "size", value = "1") }
            val pages = exchanges.withClient { client -> client.linkPages(first, maxPages = PAGES).toList() }

            pages.size shouldBe PAGES
            exchanges.requests.map { request -> request.url.toString() } shouldBe listOf(
                "$BASE/pets?size=1",
                "$BASE/pets?page=2",
                "$BASE/pets?page=3",
            )
        }

        test("follow the link in whichever line of the header it stands") {
            val style = "</app.css>; rel=preload"
            val next = """<?page={next}>; rel="next""""

            listOf(linked("$style, $next"), linked(next, style), linked(style, next)).forEach { exchanges ->
                pagesOf(exchanges).size shouldBe PAGES
                exchanges.requests.size shouldBe PAGES
            }
        }

        test("follow the link of the resource itself, next to an empty target, an umlaut and another resource") {
            val links = listOf(
                """<>; rel="self"""",
                """</pets/7/notes?page={next}>; rel="next"; anchor="/pets/7/notes"""",
                """<?page={next}>; rel="next"; title="nächste"""",
            )
            val exchanges = linked(links.joinToString(", "))

            pagesOf(exchanges).size shouldBe PAGES
            exchanges.requests.map { request -> request.url.toString() } shouldBe
                listOf("$BASE/pets", "$BASE/pets?page=2", "$BASE/pets?page=3")
        }

        test("end with a page that names no next link, a failed one, or the URL it was asked with") {
            pagesOf(linked()).size shouldBe 1
            pagesOf(answering(HttpStatusCode.NotFound, """</x>; rel="next"""")).size shouldBe 1
            pagesOf(answering(HttpStatusCode.OK, """<$BASE/pets>; rel="next"""")).size shouldBe 1
        }

        test("end with the URL they were asked with, also when a query string is a part of it") {
            val exchanges = answering(HttpStatusCode.OK, "<$BASE/pets?filter%3Da&page=1>; rel=next")
            val first = pets.change {
                queryString("filter=a")
                query(name = "page", value = "1")
            }

            exchanges.withClient { client -> client.linkPages(first).toList() }.size shouldBe 1
            exchanges.requests.size shouldBe 1
        }

        test("end with a failure when the next page lies on another origin") {
            val pages = pagesOf(linked("""<https://evil.example.org/pets?page={next}>; rel="next""""))

            pages.size shouldBe 2
            pages.last() shouldBe Exchange.Failed(CallFailure.CrossOrigin)
            pages.first().shouldBeInstanceOf<Exchange.Answered>()
        }

        test("resolve their link against the URL a redirect led to") {
            val moved = "https://api.example.com/v2/animals/list"
            val exchanges = redirected(moved) { url ->
                """<list?page=2>; rel="next"""".takeIf { url == moved }
            }

            pagesOf(exchanges).size shouldBe 2
            exchanges.urls shouldBe listOf(PETS, moved, "$moved?page=2")
        }

        test("end with a failure when a redirect led to another origin that names the next page") {
            val absolute = "<$BASE/admin/reset>; rel=next"

            listOf("</v1/admin/reset?confirm=1>; rel=next", absolute).forEach { link ->
                val exchanges = redirected(ELSEWHERE) { link }
                val pages = pagesOf(exchanges)

                pages.last() shouldBe Exchange.Failed(CallFailure.CrossOrigin)
                pages.size shouldBe 2
                exchanges.requests.size shouldBe 2
            }
            pagesOf(redirected(ELSEWHERE) { null }).size shouldBe 1
        }

        test("end with a page behind a redirect that names itself or the URL it was asked with") {
            val moved = "$BASE/animals"

            listOf(moved, PETS).forEach { target ->
                val exchanges = redirected(moved) { "<$target>; rel=next" }

                pagesOf(exchanges).size shouldBe 1
            }
        }

        test("hold at least one page, and none for a call without a URL") {
            val unbased = Exchanges(configure = { baseUrl = "" })
            val delivered = apiCall(operation = "x", method = "GET")

            shouldThrow<IllegalArgumentException> { pagesOf(Exchanges(), maxPages = 0) }
            unbased.withClient { client -> client.linkPages(delivered).toList() } shouldBe
                listOf(Exchange.Failed(CallFailure.BaseUrlMissing))
        }
    }
})
