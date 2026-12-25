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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.seconds

private const val CRLF: String = "\r\n"

private const val KEY: String = "key"

private const val IDS: String = "X-Ids"

private fun request(vararg lines: String): String {
    val head = listOf("GET $PROBE HTTP/1.1", "Host: localhost", "Connection: close")
    return (head + lines).joinToString("", postfix = CRLF) { line -> line + CRLF }
}

private suspend fun statusOf(source: CredentialSource, vararg lines: String): String {
    val security = listOf(listOf(SchemeUse(KEY, source)))
    val guarded = Operation(name = "guarded", method = "GET", path = PROBE, security = security) { reply(OK) }
    var status = ""
    onCio(
        settings = { authorizer(KEY) { Authorization.Granted(principal("caller")) } },
        routes = { operation(guarded) },
    ) { port -> status = statusLineOf(port, request(*lines)) }
    return status
}

class HeaderLinesTest : FunSpec({
    test("every line of a field is read in its order, however its name is spelled").config(timeout = 20.seconds) {
        val seen = mutableListOf<List<String>>()
        val probe = Operation(name = "probe", method = "GET", path = PROBE) { request ->
            seen += request.headers.all(IDS)
            reply(OK)
        }

        onCio(routes = { operation(probe) }) { port ->
            statusLineOf(port, request("X-Ids: 1", "Accept: a/b", "X-Ids: 2")) shouldContain "200"
            statusLineOf(port, request("X-Ids: 1", "x-ids: 2", "X-IDS: 3")) shouldContain "200"
        }

        seen shouldBe listOf(listOf("1", "2"), listOf("1", "2", "3"))
    }

    test("a credential in two lines is refused as ambiguous").config(timeout = 20.seconds) {
        val bearer = "Authorization: Bearer alice"
        val apiKey = "X-Key: alice"

        statusOf(CredentialSource.Bearer, bearer) shouldContain "200"
        statusOf(CredentialSource.Bearer, bearer, "Authorization: Bearer bob") shouldContain "401"
        statusOf(CredentialSource.Bearer, bearer, "authorization: Bearer bob") shouldContain "401"
        statusOf(CredentialSource.Header("X-Key"), apiKey) shouldContain "200"
        statusOf(CredentialSource.Header("X-Key"), apiKey, "X-Key: bob") shouldContain "401"
    }
})
