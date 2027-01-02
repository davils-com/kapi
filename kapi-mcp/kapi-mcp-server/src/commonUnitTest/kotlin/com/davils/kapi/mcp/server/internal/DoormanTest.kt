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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.server.endpoint.EndpointSettingsBuilder
import com.davils.kapi.mcp.server.fixture.FORBIDDEN
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.runtime.server.request.Request
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val HOST: String = "tools.example"

private fun statusFor(authority: String, block: EndpointSettingsBuilder.() -> Unit = {}): Int? {
    val builder = EndpointSettingsBuilder()
    builder.block()
    val request = Request.of(operation = "mcp", method = "POST", path = "/mcp") { this.authority = authority }
    return Doorman(builder.build()).refusalOf(request)?.status
}

class DoormanTest : FunSpec({
    test("an open endpoint answers for the machine alone") {
        listOf("localhost", "localhost:80", "127.0.0.1:8080", "[::1]", "[::1]:9").forEach { authority ->
            statusFor(authority) shouldBe null
        }
        listOf("", ":80", "[::1", "[::2]", "10.0.0.1", "localhost.", "localhost@evil.example").forEach { authority ->
            statusFor(authority) shouldBe FORBIDDEN
        }
    }

    test("an endpoint that lets callers in without a credential too answers for the machine alone") {
        statusFor(HOST) {
            security(bearer())
            security()
        } shouldBe FORBIDDEN
    }

    test("a secured endpoint answers for every host unless it names some") {
        statusFor(HOST) { security(bearer()) } shouldBe null
        statusFor(HOST) {
            security(bearer())
            hosts = setOf("other.example")
        } shouldBe FORBIDDEN
    }
})
