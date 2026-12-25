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
import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.principal.principal
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.server.testing.ApplicationTestBuilder

private const val UNAUTHORIZED: Int = 401

private const val UNAVAILABLE: Int = 503

private const val KEY_HEADER: String = "X-Key"

private const val TOKEN: String = "token"

private const val KEY: String = "key"

private const val CALLER: String = "alice"

private const val HOST: String = "users.internal"

private val presented: Pair<String, String> = "Authorization" to "Bearer t"

private val bearer: List<SchemeUse> = listOf(SchemeUse(TOKEN, CredentialSource.Bearer))

private val key: List<SchemeUse> = listOf(SchemeUse(KEY, CredentialSource.Header(KEY_HEADER)))

private val orders: List<List<List<SchemeUse>>> = listOf(listOf(emptyList(), bearer), listOf(bearer, emptyList()))

private val granting: Authorizer = Authorizer { Authorization.Granted(principal(CALLER)) }

private val failing: Authorizer = Authorizer { error("$HOST refused the connection") }

private suspend fun ApplicationTestBuilder.call(vararg headers: Pair<String, String>): HttpResponse =
    client.get(PROBE) { headers.forEach { [name, value] -> header(name, value) } }

private suspend fun ApplicationTestBuilder.authenticated(): HttpResponse = call(presented)

private suspend fun served(
    security: List<List<SchemeUse>>,
    settings: ServerSettingsBuilder.() -> Unit,
    block: suspend ApplicationTestBuilder.() -> Unit,
): List<String?> {
    val callers = mutableListOf<String?>()
    val probe = Operation(name = "probe", method = "GET", path = PROBE, security = security) { request ->
        callers += request.principal?.id
        reply(OK)
    }
    serve(settings = settings, routes = { operation(probe) }, block = block)
    return callers
}

class OptionalSecurityTest : FunSpec({
    context("security that is optional, in either order of its alternatives") {
        orders.forEach { security ->
            test("knows the caller of a valid token and lets one without a token in: $security") {
                val callers = served(security, settings = { authorizer(TOKEN, granting) }) {
                    authenticated().status.value shouldBe OK
                    call().status.value shouldBe OK
                }

                callers shouldBe listOf(CALLER, null)
            }

            test("does not hide that the authorizer failed: $security") {
                val callers = served(security, settings = { authorizer(TOKEN, failing) }) {
                    authenticated().status.value shouldBe UNAVAILABLE
                    call().status.value shouldBe OK
                }

                callers shouldBe listOf(null)
            }
        }
    }

    context("an authorizer that fails") {
        test("is answered with 503 and a time to wait, and written without its message") {
            val logger = RecordingLogger()
            val settings: ServerSettingsBuilder.() -> Unit = {
                this.logger = logger
                authorizer(TOKEN, failing)
            }
            served(listOf(bearer), settings) {
                val response = authenticated()

                response.status.value shouldBe UNAVAILABLE
                response.headers["Retry-After"] shouldNotBe null
                problemOf(response).code shouldBe ServerCodes.UNAVAILABLE
            }

            val record = logger.records.single()
            record.level shouldBe LogLevel.Error
            record.event.message shouldBe "The server could not check the credentials of a request."
            record.fields["error.type"] shouldBe "\"IllegalStateException\""
            record.toString() shouldNotContain HOST
        }

        test("leaves the request to another alternative that grants it") {
            val settings: ServerSettingsBuilder.() -> Unit = {
                authorizer(TOKEN, failing)
                authorizer(KEY, granting)
            }
            val callers = served(listOf(bearer, key), settings) {
                call(presented, KEY_HEADER to "k").status.value shouldBe OK
            }

            callers shouldBe listOf(CALLER)
        }

        test("does not matter where another scheme of the same alternative denies") {
            val settings: ServerSettingsBuilder.() -> Unit = {
                authorizer(TOKEN, failing)
                authorizer(KEY, Authorizer.DenyAll)
            }
            served(listOf(bearer + key), settings) {
                call(presented, KEY_HEADER to "k").status.value shouldBe UNAUTHORIZED
            }
        }
    }
})
