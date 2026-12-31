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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.server.fixture.COUNT
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.OK
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.resultOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.statement.HttpResponse
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val CALL: String = "tools/call"

private const val STREAM: String = "text/event-stream"

private const val JSON: String = "application/json"

private val echo: JsonObject =
    stateless(method = CALL, params = """{"name":"$ECHO","arguments":{"text":"hi"}}""")

private val completing: JsonObject = stateless(
    method = "completion/complete",
    params = """{"ref":{"type":"ref/resource","uri":"note://day/{day}"},"argument":{"name":"day","value":"a"}}""",
    own = objectOf("""{"progressToken":"p"}"""),
)

private suspend fun Visitor.kindOf(message: JsonObject): String {
    val response: HttpResponse = ask(message)
    response.status.value shouldBe OK
    resultOf(response).text("resultType") shouldBe "complete"
    return response.headers["Content-Type"].orEmpty()
}

class StreamingTest : FunSpec({
    test("an answer that is there soon is plain JSON") {
        serve(settings = { streamAfter = 10.seconds }) { client -> client.kindOf(echo) shouldContain JSON }
    }

    test("one that is not, or that shows its progress, is a stream") {
        val own = objectOf("""{"progressToken":"p"}""")
        val counting = stateless(method = CALL, params = """{"name":"$COUNT"}""", own = own)
        serve(settings = { streamAfter = Duration.ZERO }) { client -> client.kindOf(echo) shouldContain STREAM }
        serve(settings = { streamAfter = 10.seconds }) { client -> client.kindOf(counting) shouldContain STREAM }
    }

    test("a list is never one") {
        serve(settings = { streamAfter = Duration.ZERO }) { client ->
            client.kindOf(stateless("tools/list")) shouldContain JSON
            client.kindOf(completing) shouldContain JSON
        }
    }
})
