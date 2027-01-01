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

package com.davils.kapi.mcp.client.conformance

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.minutes

private val revisions: List<String> = listOf("2025-11-25", "2026-07-28")

private val client: String = "java -XX:TieredStopAtLevel=1 ${ConformanceClient::class.java.name}"

private val logins: List<String> = listOf("auth/wif-jwt-bearer", "auth/enterprise-managed-authorization")

class ConformanceTest : FunSpec({
    val suite = Suite.installed

    revisions.forEach { revision ->
        test("a server does what $revision requires").config(enabled = suite != null, timeout = 10.minutes) {
            ConformanceServer.serving { address ->
                suite?.failuresOf("server", "--url", address, "--requirements", revision) shouldBe ""
            }
        }

        test("a client does what $revision requires").config(enabled = suite != null, timeout = 15.minutes) {
            suite?.failuresOf("client", "--command", client, "--requirements", revision) shouldBe ""
        }
    }

    logins.forEach { login ->
        test("a client logs in with $login").config(enabled = suite != null, timeout = 2.minutes) {
            suite?.failuresOf("client", "--command", client, "--scenario", login) shouldBe ""
        }
    }
})
