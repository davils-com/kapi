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

package com.davils.kapi.runtime.server.security

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.OperationRateLimit
import com.davils.kapi.runtime.server.operation.RateLimitKey
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.webhook.DeliveryVerifier
import com.davils.kapi.runtime.server.webhook.Verdict
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.ktor.client.HttpClient
import io.ktor.client.request.basicAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import kotlin.time.Duration.Companion.minutes

private const val UNAUTHORIZED: Int = 401

private const val TOO_MANY: Int = 429

private const val SCHEME: String = "login"

private const val KEY_HEADER: String = "X-Key"

private const val RIGHT: String = "right"

private const val WRONG: String = "wrong"

private val waits: IntRange = 20..30

private fun operationOf(source: CredentialSource, limit: OperationRateLimit? = null): Operation = Operation(
    name = "probe",
    method = "POST",
    path = PROBE,
    security = listOf(listOf(SchemeUse(SCHEME, source))),
    rateLimit = limit,
) { reply(OK) }

private suspend fun statusesOf(times: Int, send: suspend () -> HttpResponse): List<Int> =
    List(times) { send().status.value }

private suspend fun keyed(client: HttpClient, key: String): HttpResponse =
    client.post(PROBE) { header(key = KEY_HEADER, value = key) }

class AuthenticationLimitTest : FunSpec({
    val limited: ServerSettingsBuilder.() -> Unit = { rateLimit(requests = 2, per = 1.minutes) }

    test("a password is not checked any more once too many failed") {
        val checked = mutableListOf<String>()
        val basic = BasicAuthorizer(
            BasicVerifier { user, password ->
                checked += password.reveal()
                principal(user).takeIf { password.reveal() == RIGHT }
            },
        )

        serve(
            settings = {
                limited()
                authorizer(SCHEME, basic)
            },
            routes = { operation(operationOf(CredentialSource.Basic)) },
        ) {
            val refused = statusesOf(times = 3) {
                client.post(PROBE) { basicAuth(username = "alice", password = WRONG) }
            }
            refused shouldContainExactly listOf(UNAUTHORIZED, UNAUTHORIZED, TOO_MANY)
            val locked = client.post(PROBE) { basicAuth(username = "alice", password = RIGHT) }

            locked.status.value shouldBe TOO_MANY
            locked.headers["Retry-After"].orEmpty().toInt() shouldBeInRange waits
            problemOf(locked).code shouldBe ServerCodes.RATE_LIMITED
            client.post(PROBE).status.value shouldBe UNAUTHORIZED
        }
        checked shouldBe listOf(WRONG, WRONG)
    }

    test("an API key counts only when it failed, by a limit of its own") {
        val keys = ApiKeyAuthorizer { key -> principal("service").takeIf { key.reveal() == RIGHT } }
        val settings: ServerSettingsBuilder.() -> Unit = { authorizer(SCHEME, keys) }
        val routes = operationOf(CredentialSource.Header(KEY_HEADER))

        serve(
            settings = {
                settings()
                authenticationLimit(failures = 1)
            },
            routes = { operation(routes) },
        ) {
            statusesOf(times = 3) { keyed(client, RIGHT) } shouldContainExactly listOf(OK, OK, OK)
            statusesOf(times = 2) { keyed(client, WRONG) } shouldContainExactly listOf(UNAUTHORIZED, TOO_MANY)
        }
        serve(
            settings = {
                settings()
                limited()
                authenticationLimit(failures = null)
            },
            routes = { operation(routes) },
        ) {
            statusesOf(times = 3) { keyed(client, WRONG) }.toSet() shouldBe setOf(UNAUTHORIZED)
        }
    }

    test("a webhook is neither read nor verified any more once too many signatures failed") {
        val verified = mutableListOf<Verdict>()
        val delivery = Operation(name = "hook", method = "POST", path = PROBE, isDelivery = true) { reply(OK) }

        serve(
            settings = {
                limited()
                verifier = DeliveryVerifier { _, _ ->
                    val verdict = Verdict.Refused("forged")
                    verified += verdict
                    verdict
                }
            },
            routes = { operation(delivery) },
        ) {
            statusesOf(times = 3) { client.post(PROBE) } shouldContainExactly
                listOf(UNAUTHORIZED, UNAUTHORIZED, TOO_MANY)
        }
        verified.size shouldBe 2
    }

    test("a limit by address counts requests before they are authorized") {
        val limit = OperationRateLimit(requests = 2, per = 1.minutes, key = RateLimitKey.Address)

        serve(routes = { operation(operationOf(CredentialSource.Basic, limit)) }) {
            statusesOf(times = 3) { client.post(PROBE) } shouldContainExactly
                listOf(UNAUTHORIZED, UNAUTHORIZED, TOO_MANY)
        }
    }
})
