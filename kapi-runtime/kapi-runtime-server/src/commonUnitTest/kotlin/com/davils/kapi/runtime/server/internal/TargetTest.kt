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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val HTTPS: Int = 443

private const val OTHER: Int = 8443

private const val PORTED: String = "example.com:443"

private const val NAMED: String = "example.com:8443"

private fun target(port: Int, version: String = "HTTP/2", host: String = "Example.com"): Target =
    Target(version = version, scheme = "https", host = host, port = port)

class TargetTest : FunSpec({
    test("the authority of HTTP/2 is the one its pseudo-header names, as Host does over HTTP/1.1") {
        authorityOf(null, target(OTHER)) shouldBe NAMED
        authorityOf(null, target(HTTPS)) shouldBe "example.com"
        authorityOf(null, target(OTHER, version = "HTTP/3")) shouldBe NAMED
        authorityOf(null, target(OTHER, host = "[2001:db8::1]")) shouldBe "[2001:db8::1]:8443"
        authorityOf(" Example.com:8443 ", target(OTHER, version = "HTTP/1.1")) shouldBe NAMED
    }

    test("a Host the request carries is kept over HTTP/2 as well") {
        authorityOf("other.example:443", target(OTHER)) shouldBe "other.example"
    }

    test("a request of HTTP/1 without a Host names no authority") {
        authorityOf(null, target(OTHER, version = "HTTP/1.0")) shouldBe ""
    }

    test("the port of a scheme without a default one is kept") {
        val custom = target(HTTPS).copy(scheme = "custom")

        authorityOf(null, custom) shouldBe PORTED
        authorityOf(PORTED, custom) shouldBe PORTED
    }
})
