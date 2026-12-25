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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.fixture.requestOf
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.SchemeUse
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val EVIL: String = "https://evil.example"

private fun admits(origin: String, source: CredentialSource? = null, allowed: Set<String>? = null): Boolean {
    val security = listOfNotNull(source?.let { found -> listOf(SchemeUse("scheme", found)) })
    val request = requestOf(headers = mapOf("origin" to listOf(origin)))
    return OriginCheck(allowed, security).admits(request)
}

class OriginCheckTest : FunSpec({
    test("a foreign origin is refused where a browser sends the credential by itself, and nowhere else") {
        val sources = listOf(
            CredentialSource.Basic,
            CredentialSource.Certificate,
            CredentialSource.Cookie("sid"),
            CredentialSource.Bearer,
            CredentialSource.Header("X-Key"),
            CredentialSource.Query("key"),
        )

        sources.map { source -> admits(EVIL, source) } shouldBe listOf(false, false, false, true, true, true)
        admits(EVIL) shouldBe true
    }

    test("the origin of the request itself is admitted, but not over a weaker scheme") {
        val basic = CredentialSource.Basic

        admits("https://example.com", basic) shouldBe true
        admits("https://EXAMPLE.com:443", basic) shouldBe true
        admits("http://example.com", basic) shouldBe false
        admits("example.com", basic) shouldBe false
        admits("https://", basic) shouldBe false
    }

    test("an allowed origin is one word in lower case with a scheme and a host, or one of the two special ones") {
        listOf("*", "null", "https://app.example", "https://app.example:8443", "app://local").forEach { origin ->
            Origins.isValid(origin) shouldBe true
        }
        listOf(
            "",
            "app.example",
            "://app.example",
            "https://",
            "https://App.example",
            "https://app example",
            "https://äpp.example",
            "https://app.example/",
            "https://user@app.example",
        ).forEach { origin -> Origins.isValid(origin) shouldBe false }
    }
})
