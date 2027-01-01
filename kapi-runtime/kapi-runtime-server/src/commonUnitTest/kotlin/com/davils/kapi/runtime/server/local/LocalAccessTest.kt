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

import com.davils.kapi.runtime.server.apiServer
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kapi.runtime.server.security.PresentedCredential
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.withContext

private const val ADA: String = "ada"

private const val SECOND: String = "second"

private const val OK: Int = 200

private const val UNAUTHORIZED: Int = 401

private const val FORBIDDEN: Int = 403

private const val UNAVAILABLE: Int = 503

private const val LONGEST: Int = 10_000

private const val OUTER: String = "outer"

private const val INNER: String = "inner"

private const val READ: String = "read"

private const val WRITE: String = "write"

private fun bearer(scheme: String, vararg scopes: String): List<SchemeUse> =
    listOf(SchemeUse(scheme = scheme, source = CredentialSource.Bearer, scopes = scopes.toSet()))

private fun guarded(vararg security: List<SchemeUse>): Operation =
    Operation(name = "pets", method = "GET", path = "/pets", security = security.toList()) { request ->
        val named = request.principals.entries.joinToString { [scheme, principal] -> "$scheme=${principal.id}" }
        reply(OK) { text("${request.principal?.id ?: "none"} $named") }
    }

private val readers: Authorizer = Authorizer { attempt ->
    val token = (attempt.credential as PresentedCredential.Token).token.reveal()
    check(token != "down") { "The user store is down" }
    val refusal = Authorization.Forbidden(setOf(WRITE)).takeIf { WRITE in attempt.scopes }
    (refusal ?: Authorization.Granted(principal(ADA))).takeIf { token == ADA } ?: Authorization.InvalidToken
}

private fun arrived(token: String?): LocalOrigin {
    val request = Request.of(operation = "mcp", method = "POST", path = "/mcp") {
        token?.let { text -> header(name = "Authorization", value = "Bearer $text") }
    }
    return LocalOrigin.Arrived(request, listOf(bearer(OUTER, "use")))
}

private suspend fun answerFor(
    operation: Operation,
    origin: LocalOrigin?,
    schemes: Map<String, String> = mapOf(INNER to OUTER),
): Pair<Int, String> {
    val routes = LocalRoutes(apiServer { authorizer(OUTER, readers) }, routesOf(operation), schemes)
    val request = LocalRequest(operation = "pets", method = "GET", path = "/pets")
    val reply = origin?.let { found -> withContext(found) { routes.serve(request, LONGEST) } }
        ?: routes.serve(request, LONGEST)
    return reply.reply().status to reply.reply().text()
}

class LocalAccessTest : FunSpec({
    context("a caller who arrived over HTTP") {
        test("is checked again for the scopes of the operation") {
            answerFor(guarded(bearer(INNER, READ)), arrived(ADA)) shouldBe (OK to "ada inner=ada")
            answerFor(guarded(bearer(INNER, WRITE)), arrived(ADA)).first shouldBe FORBIDDEN
        }

        test("without a valid credential is not let in") {
            answerFor(guarded(bearer(INNER)), arrived("other")).first shouldBe UNAUTHORIZED
            answerFor(guarded(bearer(INNER)), arrived(null)).first shouldBe UNAUTHORIZED
        }

        test("passes only the schemes that were mapped") {
            answerFor(guarded(bearer(INNER)), arrived(ADA), emptyMap()).first shouldBe FORBIDDEN
            answerFor(guarded(bearer(INNER)), arrived(ADA), mapOf(INNER to "none")).first shouldBe FORBIDDEN
            answerFor(guarded(bearer(INNER) + bearer(SECOND)), arrived(ADA)).first shouldBe FORBIDDEN
            answerFor(guarded(bearer(SECOND), bearer(INNER)), arrived(ADA)).first shouldBe OK
        }

        test("reaches an open operation") {
            answerFor(guarded(), arrived(ADA), emptyMap()).first shouldBe OK
            answerFor(guarded(emptyList(), bearer(SECOND)), arrived(ADA), emptyMap()).first shouldBe OK
        }

        test("waits while nobody can check the credential") {
            answerFor(guarded(bearer(INNER)), arrived("down")).first shouldBe UNAVAILABLE
        }
    }

    context("a caller the application vouches for") {
        val ada = LocalOrigin.Vouched(principal(ADA), setOf(READ))

        test("may do what the scopes say") {
            answerFor(guarded(bearer(INNER, READ)), ada) shouldBe (OK to "ada inner=ada")
            answerFor(guarded(bearer(INNER, WRITE)), ada).first shouldBe FORBIDDEN
            answerFor(guarded(bearer(INNER, READ)), ada, emptyMap()).first shouldBe FORBIDDEN
        }

        test("reaches an open operation as who it is") {
            answerFor(guarded(), ada, emptyMap()) shouldBe (OK to "ada ")
        }
    }

    context("nobody") {
        test("reaches open operations alone") {
            answerFor(guarded(), origin = null) shouldBe (OK to "none ")
            answerFor(guarded(bearer(INNER)), origin = null).first shouldBe UNAUTHORIZED
        }
    }

    test("an origin shows no credential") {
        arrived("ada-token").toString() shouldNotContain "ada-token"
        LocalOrigin.Vouched(principal(ADA), setOf(READ)).toString() shouldNotContain READ
    }
})
