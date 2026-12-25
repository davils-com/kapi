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
import com.davils.kapi.runtime.server.admission.AdmissionDecision
import com.davils.kapi.runtime.server.admission.OperationAdmission
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.internal.CountingPermit
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.server.testing.ApplicationTestBuilder
import kotlin.time.Duration.Companion.minutes

private const val TOO_MANY: Int = 429

private const val PROBED: String = "probe"

private const val APP: String = "app"

private const val USER: String = "user"

private const val APP_KEY: String = "api_key"

private const val USER_KEY: String = "X-User"

private const val SHOP: String = "shop-app"

private const val ALICE: String = "alice"

private const val SECRET: String = "shop-secret"

private val both: List<List<SchemeUse>> = listOf(
    listOf(SchemeUse(APP, CredentialSource.Header(APP_KEY)), SchemeUse(USER, CredentialSource.Header(USER_KEY))),
)

private val callers: ServerSettingsBuilder.() -> Unit = {
    authorizer(APP, ApiKeyAuthorizer { principal(SHOP) })
    authorizer(USER, ApiKeyAuthorizer { key -> principal(key.reveal()) })
}

private suspend fun ApplicationTestBuilder.statusOf(user: String): Int {
    val response = client.get(PROBE) {
        header(key = APP_KEY, value = SECRET)
        header(key = USER_KEY, value = user)
    }
    return response.status.value
}

class SeveralSchemesTest : FunSpec({
    test("the handler finds the principal of every scheme that authorized the request") {
        val seen = mutableListOf<Map<String, String>>()
        val probe = Operation(name = PROBED, method = "GET", path = PROBE, security = both) { request ->
            seen += request.principals.mapValues { [_, caller] -> caller.id }
            reply(OK)
        }

        serve(settings = callers, routes = { operation(probe) }) {
            statusOf(user = ALICE) shouldBe OK
        }

        seen shouldBe listOf(mapOf(APP to SHOP, USER to ALICE))
    }

    test("two users of one app have a budget each") {
        val probe = Operation(name = PROBED, method = "GET", path = PROBE, security = both) { reply(OK) }
        val limited: ServerSettingsBuilder.() -> Unit = {
            callers()
            rateLimit(requests = 1, per = 1.minutes)
        }

        serve(settings = limited, routes = { operation(probe) }) {
            listOf(ALICE, "bob", ALICE).map { user -> statusOf(user) } shouldBe listOf(OK, OK, TOO_MANY)
        }
    }

    test("the header field of an API key is masked for the handler and the admission") {
        val shown = mutableListOf<String>()
        val probe = Operation(name = PROBED, method = "GET", path = PROBE, security = both) { request ->
            shown += request.headers.toString()
            reply(OK)
        }
        val admitting = OperationAdmission { _, headers, _ ->
            shown += headers.toString()
            AdmissionDecision.Admitted(CountingPermit())
        }
        val admitted: ServerSettingsBuilder.() -> Unit = {
            callers()
            admission(admitting)
        }

        serve(settings = admitted, routes = { operation(probe) }) {
            statusOf(user = ALICE) shouldBe OK
        }

        shown.size shouldBe 2
        shown.forEach { text -> text shouldNotContain SECRET }
    }
})
