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

package com.davils.kapi.runtime.server.operation

import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kapi.runtime.server.security.Authorizer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.get
import io.ktor.client.request.header

private const val MEMBER: String = "resource_metadata"

private const val SCOPE: String = "scope="

private const val URL: String = "https://api.example/.well-known/oauth-protected-resource"

private const val TOKENS: String = "tokens"

private const val OK: Int = 200

private val strict: Authorizer = Authorizer { attempt -> Authorization.Forbidden(attempt.scopes) }

private fun operationOf(vararg uses: SchemeUse): Operation =
    Operation(name = "probe", method = "GET", path = PROBE, security = listOf(uses.toList())) { reply(OK) }

private fun bearer(vararg scopes: String): SchemeUse =
    SchemeUse(scheme = TOKENS, source = CredentialSource.Bearer, scopes = scopes.toSet())

private suspend fun challengeOf(operation: Operation, token: String? = null): String {
    var challenge = ""
    serve(settings = { authorizer(TOKENS, strict) }, routes = { operation(operation) }) {
        val response = client.get(PROBE) {
            token?.let { text -> header(key = "Authorization", value = "Bearer $text") }
        }
        val challenges = response.headers.getAll("WWW-Authenticate")
        challenge = challenges?.joinToString().orEmpty()
    }
    return challenge
}

class ResourceMetadataTest : FunSpec({
    test("a client without a token learns where to get one and for what") {
        val operation = operationOf(bearer("read", "write"))
        val challenge = challengeOf(operation.withResourceMetadata(URL))
        challenge shouldContain """scope="read write""""
        challenge shouldContain """resource_metadata="$URL""""
        challengeOf(operationOf(bearer()).withResourceMetadata(URL)) shouldNotContain SCOPE
    }

    test("a client with too little learns it too") {
        val challenge = challengeOf(operationOf(bearer("read")).withResourceMetadata(URL), token = "t")
        challenge shouldContain """error="insufficient_scope", scope="read", resource_metadata="$URL""""
    }

    test("an operation that says nothing keeps its challenge") {
        challengeOf(operationOf(bearer("read"))) shouldNotContain MEMBER
        challengeOf(operationOf(bearer("read"))) shouldNotContain SCOPE
        challengeOf(operationOf(bearer("read")), token = "t") shouldNotContain MEMBER
    }

    test("a scheme without tokens names no metadata") {
        val basic = SchemeUse(scheme = TOKENS, source = CredentialSource.Basic)
        challengeOf(operationOf(basic).withResourceMetadata(URL)) shouldNotContain MEMBER
    }

    test("the operation stays what it is") {
        val operation = Operation(
            name = "n",
            method = "POST",
            path = "/n",
            security = listOf(listOf(bearer("read"))),
            isStreaming = true,
        ) { reply(OK) }
        val described = operation.withResourceMetadata(URL)
        described.name shouldBe operation.name
        described.path shouldBe operation.path
        described.security shouldBe operation.security
        described.isStreaming shouldBe true
        described.handler shouldBe operation.handler
    }

    test("the metadata has an absolute URL that needs no quoting") {
        listOf("", "/x", "ftp://a", "https://a b", "https://a\"b", "https://a\\b", "https://ä").forEach { url ->
            shouldThrow<IllegalArgumentException> { operationOf(bearer()).withResourceMetadata(url) }
        }
        operationOf(bearer()).withResourceMetadata("http://localhost:1/x")
    }
})
