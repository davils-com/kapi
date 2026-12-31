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

package com.davils.kapi.runtime.client.oauth

import com.davils.kapi.runtime.core.response.headersOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

private const val FIELD: String = "WWW-Authenticate"

private const val PLACE: String = "https://api.example.com/.well-known/oauth-protected-resource/mcp"

private fun read(vararg lines: String): List<AuthenticationChallenge> =
    AuthenticationChallenge.of(headersOf(mapOf(FIELD to lines.toList())))

class AuthenticationChallengeTest : FunSpec({
    context("a challenge") {
        test("names the error, the scopes and where the metadata of the resource is") {
            val line = """Bearer realm="api", error="insufficient_scope", scope="a:read  b:write", """ +
                """resource_metadata="$PLACE""""

            val challenge = read(line).single()

            challenge.isOf("bearer") shouldBe true
            challenge.isOf("Basic") shouldBe false
            challenge.error shouldBe "insufficient_scope"
            challenge.scopes shouldBe setOf("a:read", "b:write")
            challenge.resourceMetadata shouldBe PLACE
        }

        test("without parameters names nothing") {
            val challenge = read("Negotiate").single()

            challenge.parameters shouldBe emptyMap()
            challenge.scopes.shouldBeEmpty()
            listOf(challenge.error, challenge.resourceMetadata) shouldBe listOf(null, null)
        }

        test("keeps the first of two parameters with one name") {
            read("""Bearer error="first", ERROR="second"""").single().error shouldBe "first"
        }

        test("does not show what the server wrote") {
            val challenge = read("""Bearer error="detail"""").single()

            challenge.toString() shouldNotContain "detail"
        }
    }

    context("an answer") {
        test("holds every challenge, in one line or in several") {
            val schemes = read("""Bearer a="1", DPoP algs="ES256"""", "Basic realm=x").map { found -> found.scheme }

            schemes shouldBe listOf("Bearer", "DPoP", "Basic")
        }

        test("without a challenge holds none") {
            AuthenticationChallenge.of(headersOf(emptyMap())).shouldBeEmpty()
            read("", ",", "=").shouldBeEmpty()
        }
    }
})
