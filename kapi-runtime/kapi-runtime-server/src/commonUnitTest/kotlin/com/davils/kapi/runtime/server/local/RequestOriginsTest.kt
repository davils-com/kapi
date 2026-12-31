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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.server.local

import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val APP: String = "https://app.example"

private fun isAllowed(vararg origins: String, allowed: Set<String> = emptySet()): Boolean {
    val request = Request.of(operation = "mcp", method = "POST", path = "/mcp") {
        authority = "api.example"
        origins.forEach { origin -> header(name = "Origin", value = origin) }
    }
    return RequestOrigins.areAllowed(request, allowed)
}

class RequestOriginsTest : FunSpec({
    test("a request that no page sent and one of the own pages are allowed") {
        isAllowed() shouldBe true
        isAllowed("https://api.example") shouldBe true
    }

    test("a page of someone else needs to be listed") {
        isAllowed(APP) shouldBe false
        isAllowed("null") shouldBe false
        isAllowed(APP, allowed = setOf("https://App.example")) shouldBe true
        isAllowed("https://api.example", APP) shouldBe false
    }
})
