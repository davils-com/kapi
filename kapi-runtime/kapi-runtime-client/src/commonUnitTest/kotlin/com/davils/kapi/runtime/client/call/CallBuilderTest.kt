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

package com.davils.kapi.runtime.client.call

import com.davils.kapi.runtime.client.fixture.BASE
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.JSON
import com.davils.kapi.runtime.core.codec.multipart.Boundary
import com.davils.kapi.runtime.core.header.IdempotencyKey
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterEntry
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kapi.runtime.core.wire.FilePart
import com.davils.kore.core.concurrency.Criticality
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.Json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val QUERY_STRING: String = "querystring"

private const val PETS: String = "/pets"

private const val ID: String = "id"

private const val GET_PET: String = "getPet"

private const val TRACE: String = "X-Trace"

private const val OTHER: String = "X-Other"

private const val SESSION: String = "session"

private const val BOUNDARY: String = "kapi-test-boundary"

private const val CONTROL: String = "a\r\nb"

private const val LENGTH: Long = 5

private val simple: ParameterFormat = simple(ID)

private val bearer: List<SecurityUse> = listOf(SecurityUse("bearer", CredentialPlacement.Bearer))

private val json: MediaType = MediaType.parse(JSON)

private fun simple(name: String): ParameterFormat =
    ParameterFormat(name = name, style = ParameterStyle.Simple, isExploded = false)

private fun form(name: String): ParameterFormat =
    ParameterFormat(name = name, style = ParameterStyle.Form, isExploded = true)

private fun raw(name: String): ParameterFormat =
    ParameterFormat(name = name, style = ParameterStyle.Cookie, isExploded = false)

private fun text(value: String): ParameterValue = ParameterValue.Text(value)

private fun entries(vararg pairs: Pair<String, String>): List<ParameterEntry> =
    pairs.map { [name, value] -> ParameterEntry(name = name, value = value) }

private fun multipart(configure: MultipartBuilder.() -> Unit): Call =
    apiCall(operation = "upload", method = "POST") { multipart(Boundary(BOUNDARY), configure) }

private fun contentOf(call: Call): String = call.body?.run { content.decodeToString() }.orEmpty()

private fun file(content: String, filename: String? = null, contentType: String? = null): FilePart =
    FilePart(content = content.encodeToByteString(), filename = filename, contentType = contentType)

private val idempotent: List<String> = listOf("GET", "HEAD", "PUT", "DELETE")

class CallBuilderTest : FunSpec({
    context("a call that is built") {
        test("has its path, its parameters, what it accepts, its body and its security in their order") {
            val body = "{}".encodeToByteString()
            val call = apiCall(operation = GET_PET, method = "PUT") {
                path("/pets/")
                path(simple, text("a b"))
                path("/notes")
                query(form("tag"), ParameterValue.Items(listOf("x", "y")))
                query(name = "page", value = "2")
                header(simple(TRACE), text("t1"))
                cookie(form(SESSION), text("s1"))
                accept(MediaRange.Json)
                body(json, body)
                security(bearer)
            }

            call.method shouldBe "PUT"
            call.path shouldBe "/pets/a%20b/notes"
            call.query shouldBe entries("tag" to "x", "tag" to "y", "page" to "2")
            call.headers shouldBe entries(TRACE to "t1")
            call.cookies shouldBe entries(SESSION to "s1")
            call.accept shouldBe listOf(MediaRange.Json)
            call.body shouldBe Body(json, body)
            call.security shouldBe listOf(bearer)
            call.refusal shouldBe null
        }

        test("carries the body a codec wrote and is refused when no codec wrote one") {
            val body = Body(json, "{}".encodeToByteString())
            val written = apiCall(operation = GET_PET, method = "POST") { encoded(body) }
            val unwritten = apiCall(operation = GET_PET, method = "POST") { encoded(null) }

            written.body shouldBe body
            written.refusal shouldBe null
            unwritten.body shouldBe null
            unwritten.refusal shouldBe CallFailure.ParameterRefused("body")
        }

        test("keeps its method as written, because methods are case-sensitive, and refuses one that is no token") {
            val lower = apiCall(operation = GET_PET, method = "purge")
            val upper = apiCall(operation = GET_PET, method = "PURGE")
            val spaced = apiCall(operation = GET_PET, method = "G ET")
            val empty = apiCall(operation = GET_PET, method = "")

            lower.method shouldBe "purge"
            upper.method shouldBe "PURGE"
            lower.refusal shouldBe null
            spaced.refusal shouldBe CallFailure.ParameterRefused("method")
            empty.refusal shouldBe CallFailure.ParameterRefused("method")
        }

        test("is refused when a value would change its path, and names the first parameter that would") {
            val call = apiCall(operation = GET_PET, method = "GET") {
                path("/pets/")
                path(simple, text(".."))
                path(simple("other"), text("."))
            }

            call.refusal shouldBe CallFailure.PathRefused(ID)
        }

        test("is refused when a header or a cookie could inject another field") {
            val header = apiCall(operation = GET_PET, method = "GET") { header(simple(TRACE), text("a\r\nX-Evil: 1")) }
            val raw = apiCall(operation = GET_PET, method = "GET") { header(name = "X Bad", value = "v") }
            val cookie = apiCall(operation = GET_PET, method = "GET") { cookie(raw(SESSION), text("a; admin=1")) }

            header.refusal shouldBe CallFailure.ParameterRefused(TRACE)
            raw.refusal shouldBe CallFailure.ParameterRefused("X Bad")
            cookie.refusal shouldBe CallFailure.ParameterRefused(SESSION)
            header.headers.shouldBeEmpty()
            cookie.cookies.shouldBeEmpty()
        }

        test("encodes a cookie in the form style and refuses in the cookie style what it cannot carry") {
            val encoded = apiCall(operation = GET_PET, method = "GET") { cookie(form(SESSION), text("a; admin=100%")) }
            val list = ParameterValue.Items(listOf("a,admin"))
            val joined = apiCall(operation = GET_PET, method = "GET") { cookie(raw(SESSION), list) }

            encoded.cookies shouldBe entries(SESSION to "a%3B%20admin%3D100%25")
            encoded.refusal shouldBe null
            joined.refusal shouldBe CallFailure.ParameterRefused(SESSION)
        }

        test("is refused when a value would leave its segment empty") {
            val call = apiCall(operation = GET_PET, method = "DELETE") {
                path("/users/")
                path(simple, text(""))
                path("/sessions")
            }

            call.refusal shouldBe CallFailure.PathRefused(ID)
        }

        test("is refused when an item holds the delimiter its style cannot encode") {
            val list = ParameterValue.Items(listOf("a|b"))
            val piped = ParameterFormat(name = "tag", style = ParameterStyle.PipeDelimited, isExploded = false)
            val query = apiCall(operation = GET_PET, method = "GET") { query(piped, list) }
            val header = apiCall(operation = GET_PET, method = "GET") {
                header(simple(TRACE), ParameterValue.Items(listOf("a,b")))
            }

            query.refusal shouldBe CallFailure.ParameterRefused("tag")
            query.query.shouldBeEmpty()
            header.refusal shouldBe CallFailure.ParameterRefused(TRACE)
        }

        test("sends a query string encoded strictly, before its query parameters") {
            val call = apiCall(operation = GET_PET, method = "GET") {
                path(PETS)
                queryString("""{"a":"x y&z=1#é~"}""")
                query(name = "page", value = "2")
            }
            val exchanges = Exchanges()

            call.queryString shouldBe "%7B%22a%22%3A%22x%20y%26z%3D1%23%C3%A9~%22%7D"
            exchanges.execute(call)

            exchanges.urls shouldBe listOf("$BASE/pets?%7B%22a%22%3A%22x%20y%26z%3D1%23%C3%A9~%22%7D&page=2")
        }

        test("sends no query for an empty query string and keeps it through a change") {
            val empty = apiCall(operation = GET_PET, method = "GET") { queryString("") }
            val exchanges = Exchanges()

            exchanges.execute(empty.change { path(PETS) })

            empty.queryString shouldBe ""
            empty.change { }.queryString shouldBe ""
            exchanges.urls shouldBe listOf("$BASE/pets")
        }

        test("refuses a query string without UTF-8 and a second one") {
            val lone = apiCall(operation = GET_PET, method = "GET") { queryString("a\uD800") }
            val swapped = apiCall(operation = GET_PET, method = "GET") { queryString("\uDC00\uD800") }
            val twice = apiCall(operation = GET_PET, method = "GET") {
                queryString("a")
                queryString("b")
            }
            val paired = apiCall(operation = GET_PET, method = "GET") { queryString("😀") }

            lone.refusal shouldBe CallFailure.ParameterRefused(QUERY_STRING)
            swapped.refusal shouldBe CallFailure.ParameterRefused(QUERY_STRING)
            twice.refusal shouldBe CallFailure.ParameterRefused(QUERY_STRING)
            twice.queryString shouldBe "a"
            paired.queryString shouldBe "%F0%9F%98%80"
        }

        test("refuses half an emoji in a path, a query, a form and the parts of a form") {
            val half = "a\uD83D"
            val whole = apiCall(operation = GET_PET, method = "GET") {
                query(name = "q", value = "😀")
                form { field(name = "q", value = "😀") }
            }
            val refusals = listOf<CallBuilder.() -> Unit>(
                { query(name = "q", value = half) },
                { query(ParameterFormat("q", ParameterStyle.Form, isExploded = true), ParameterValue.Text(half)) },
                { form { field(name = "q", value = half) } },
                { multipart { text(name = "q", value = half) } },
                { multipart { file(name = "q", file = FilePart(content = ByteString(), filename = half)) } },
            ).map { configure -> apiCall(operation = GET_PET, method = "GET", configure = configure).refusal }
            val names = listOf<CallBuilder.() -> Unit>(
                { query(name = half, value = "a") },
                { multipart { text(name = half, value = "a") } },
                {
                    form {
                        field(name = half, value = "a")
                        field(name = "q", value = half)
                    }
                },
            ).map { configure -> apiCall(operation = GET_PET, method = "GET", configure = configure).refusal }
            val path = apiCall(operation = GET_PET, method = "GET") {
                path(ParameterFormat("id", ParameterStyle.Simple, isExploded = false), ParameterValue.Text(half))
            }

            whole.refusal shouldBe null
            whole.body.shouldNotBeNull().content shouldBe "q=%F0%9F%98%80".encodeToByteString()
            refusals.toSet() shouldBe setOf(CallFailure.ParameterRefused("q"))
            names.toSet() shouldBe setOf(CallFailure.ParameterRefused(half))
            path.refusal shouldBe CallFailure.PathRefused("id")
        }

        test("is idempotent by its method or by its document, and retryable with a key as well") {
            val get = apiCall(operation = GET_PET, method = "GET")
            val post = apiCall(operation = GET_PET, method = "POST")
            val marked = apiCall(operation = GET_PET, method = "POST") { idempotent() }
            val keyed = apiCall(operation = GET_PET, method = "POST") { idempotencyKey(IdempotencyKey("k-1")) }
            val random = apiCall(operation = GET_PET, method = "POST") { idempotencyKey() }
            val calls = listOf(get, post, marked, keyed)

            calls.map(Call::isIdempotent) shouldBe listOf(true, false, true, false)
            calls.map(Call::isRetryable) shouldBe listOf(true, false, true, true)
            random.idempotencyKey shouldNotBe null
        }

        test("is not idempotent when it says so, whatever its method is, and stays so when it changes") {
            idempotent.forEach { method ->
                val once = apiCall(operation = GET_PET, method = method) { isIdempotent = false }
                val changed = once.change { path("/pets") }
                val keyed = once.change { idempotencyKey(IdempotencyKey("k-1")) }

                listOf(once, changed).map(Call::isRetryable) shouldBe listOf(false, false)
                changed.isIdempotent shouldBe false
                keyed.isRetryable shouldBe true
                once.change { idempotent() }.isRetryable shouldBe true
            }
        }

        test("is refused for a time that is not above zero, and allows one without an end") {
            listOf(Duration.ZERO, (-1).seconds).forEach { limit ->
                val calls = listOf(
                    apiCall(operation = GET_PET, method = "GET") { timeout(request = limit) },
                    apiCall(operation = GET_PET, method = "GET") { timeout(connect = limit) },
                    apiCall(operation = GET_PET, method = "GET") { timeout(socket = limit) },
                )

                calls.map(Call::refusal).toSet() shouldBe setOf(CallFailure.ParameterRefused("timeout"))
            }
            apiCall(operation = GET_PET, method = "GET") { timeout(request = Duration.INFINITE) }.refusal shouldBe null
        }

        test("is refused for a value JSON cannot hold, when it is built and when it changes") {
            val refused = CallFailure.ParameterRefused("body")
            val writing: CallBuilder.() -> Unit = {
                body(MediaType.Json, Json.encodeToString(Double.NaN).encodeToByteString())
            }

            apiCall(operation = GET_PET, method = "POST", configure = writing).refusal shouldBe refused
            apiCall(operation = GET_PET, method = "POST").change(writing).refusal shouldBe refused
        }

        test("allows no time and no repetition of its own unless it says so") {
            val plain = apiCall(operation = GET_PET, method = "GET")
            val limited = apiCall(operation = GET_PET, method = "GET") { timeout(request = 5.seconds) }

            plain.timeout shouldBe null
            limited.timeout shouldBe Timeout(request = 5.seconds)
            limited.timeout?.run { toString() } shouldBe "Timeout(request=5s, connect=none, socket=none)"
        }

        test("names its operation and its method and nothing it carries") {
            val call = apiCall(operation = GET_PET, method = "GET") { header(name = "X-Api-Key", value = "secret") }

            call.toString() shouldBe "Call(getPet, GET)"
            call.toString() shouldNotContain "secret"
        }
    }

    context("a call that is changed") {
        test("keeps what it held and adds what the change adds") {
            val call = apiCall(operation = GET_PET, method = "GET") {
                path(PETS)
                header(name = TRACE, value = "t1")
            }
            val changed = call.change { header(name = OTHER, value = "o") }

            changed.path shouldBe PETS
            changed.headers shouldBe entries(TRACE to "t1", OTHER to "o")
            call.change { } shouldBe call
            call.hashCode() shouldBe call.change { }.hashCode()
            changed shouldNotBe call
            call.equals(GET_PET) shouldBe false
        }
    }

    context("the criticality of a call") {
        test("is none unless the call declares one, and is kept by a change and part of its equality") {
            val plain = apiCall(operation = GET_PET, method = "GET") { path(PETS) }
            val marked = plain.change { criticality = Criticality.Sheddable }

            plain.criticality shouldBe null
            marked.criticality shouldBe Criticality.Sheddable
            marked.change { }.criticality shouldBe Criticality.Sheddable
            marked.change { criticality = Criticality.CriticalPlus }.criticality shouldBe Criticality.CriticalPlus
            marked shouldNotBe plain
            marked.toString() shouldNotContain "sheddable"
        }
    }

    context("a call that streams") {
        test("carries its upload or its upgrade and is no longer replayable") {
            val chunks = flowOf("hello".encodeToByteString())
            val upload = apiCall(operation = "build", method = "POST") { upload(MediaType.OctetStream, chunks, LENGTH) }
            val upgrade = apiCall(operation = "attach", method = "POST") { upgrade("tcp", chunks) }
            val streamed = upload.upload

            streamed?.length shouldBe LENGTH
            streamed?.run { chunks.toList() } shouldBe chunks.toList()
            upload.isReplayable shouldBe false
            upgrade.upgrade?.protocol shouldBe "tcp"
            upgrade.isRetryable shouldBe false
            Upload(MediaType.OctetStream, emptyFlow()).toString() shouldBe
                "Upload(application/octet-stream, length=unknown)"
            Upgrade("tcp").toString() shouldBe "Upgrade(tcp)"
            val silent = apiCall(operation = "attach", method = "POST") { upgrade("tcp") }
            silent.upgrade?.run { input.toList() } shouldBe emptyList()
        }

        test("reads the content of a channel when it is sent") {
            val call = apiCall(operation = "build", method = "POST") {
                upload(MediaType.OctetStream, ByteReadChannel("channel"))
            }
            val chunks = call.upload?.chunks

            chunks?.toList() shouldBe listOf("channel".encodeToByteString())
        }
    }

    context("the form of a call") {
        test("is its fields in their order, encoded by the form encoder of the runtime core") {
            val call = apiCall(operation = "login", method = "POST") {
                form {
                    field(name = "user", value = "a b")
                    fields(name = "scope", values = listOf("read", "write&delete"))
                }
            }

            call.body?.contentType shouldBe MediaType.FormUrlEncoded
            contentOf(call) shouldBe "user=a+b&scope=read&scope=write%26delete"
        }
    }

    context("the parts of a call") {
        test("are its fields, files and parts with their names and types") {
            val call = multipart {
                text(name = "name", value = "Rex")
                texts(name = "tag", values = listOf("a"))
                file(name = "photo", file = file(content = "1", filename = "../a.gif", contentType = "image/gif"))
                file(name = "declared", file = file(content = "2"), contentType = json)
                files(name = "bare", files = listOf(file(content = "3")))
                part(name = "meta", contentType = json, content = "{}".encodeToByteString())
            }
            val content = contentOf(call)

            call.body?.run { contentType.toString() } shouldBe "multipart/form-data; boundary=$BOUNDARY"
            content shouldContain """name="name""""
            content shouldContain """filename="a.gif""""
            content shouldContain "Content-Type: image/gif"
            content shouldContain """name="declared""""
            content shouldContain "Content-Type: application/json"
            content shouldContain "Content-Type: application/octet-stream"
            call.refusal shouldBe null
        }

        test("are refused for a name with a control character or a part that holds the boundary") {
            val named = multipart { text(name = CONTROL, value = "x") }
            val holding = multipart { text(name = "a", value = "\r\n--$BOUNDARY") }

            named.refusal shouldBe CallFailure.ParameterRefused(CONTROL)
            holding.refusal shouldBe CallFailure.ParameterRefused("multipart")
            holding.body?.content shouldBe ByteString()
        }
    }
})
