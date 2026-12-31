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

import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.FORBIDDEN
import com.davils.kapi.mcp.server.fixture.OK
import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.UNAUTHORIZED
import com.davils.kapi.mcp.server.fixture.USE
import com.davils.kapi.mcp.server.fixture.WHOAMI
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.by
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.tokens
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.JsonObject

private const val METADATA: String = "/.well-known/oauth-protected-resource/mcp"

private const val CHALLENGE: String = "WWW-Authenticate"

private val whoami: JsonObject = stateless(method = "tools/call", params = """{"name":"$WHOAMI"}""")

private fun EndpointSettingsBuilder.secured() {
    security(bearer(USE))
    resource("https://tools.example/mcp") {
        authorizationServer("https://login.example")
        scopes(USE)
        name = "Notes"
        documentation = "https://tools.example/docs"
    }
}

private fun ServerSettingsBuilder.checking() {
    authorizer(TOKENS, tokens)
}

class SecuredTest : FunSpec({
    test("a client without a token learns where to get one") {
        serve(settings = { secured() }, server = { checking() }) { client ->
            val response = client.ask(whoami)
            response.status.value shouldBe UNAUTHORIZED
            val challenge = response.headers[CHALLENGE].orEmpty()
            challenge shouldContain """resource_metadata="https://tools.example$METADATA""""
            challenge shouldContain """scope="$USE""""
        }
    }

    test("a client with too little learns what it lacks") {
        serve(settings = { secured() }, server = { checking() }) { client ->
            val response = client.ask(whoami) { by("guest") }
            response.status.value shouldBe FORBIDDEN
            val challenge = response.headers[CHALLENGE].orEmpty()
            challenge shouldContain """error="insufficient_scope""""
            challenge shouldContain """scope="$USE""""
            challenge shouldContain "resource_metadata="
        }
    }

    test("a tool knows who calls it") {
        serve(settings = { secured() }, server = { checking() }) { client ->
            val response = client.ask(whoami) { by(ADA) }
            response.status.value shouldBe OK
            answerOf(response).toString() shouldContain ADA
        }
    }

    test("the description of the resource is open to everyone") {
        serve(settings = { secured() }, server = { checking() }) { client ->
            val response = client.get(METADATA)
            response.status.value shouldBe OK
            response.headers["Content-Type"] shouldBe "application/json"
            objectOf(response.bodyAsText()) shouldBe objectOf(
                """{"resource":"https://tools.example/mcp","authorization_servers":["https://login.example"],""" +
                    """"scopes_supported":["$USE"],"bearer_methods_supported":["header"],""" +
                    """"resource_name":"Notes","resource_documentation":"https://tools.example/docs"}""",
            )
        }
    }
})
