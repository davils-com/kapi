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

package com.davils.kapi.mcp.testing.server

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.endpoint.endpoint
import com.davils.kapi.mcp.server.serverProfile
import com.davils.kapi.mcp.testing.approval.RecordingApprovals
import com.davils.kapi.mcp.testing.fixture.WRITE
import com.davils.kapi.mcp.testing.fixture.WRITTEN
import com.davils.kapi.mcp.testing.fixture.catalogOf
import com.davils.kapi.mcp.testing.fixture.given
import com.davils.kapi.mcp.testing.fixture.textOf
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kapi.runtime.server.security.PresentedCredential
import com.davils.kore.core.outcome.failureOrNull
import com.davils.kore.core.outcome.getOrNull
import com.davils.kore.core.principal.principal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val TOKENS: String = "tokens"

private val profile: ServerProfile = serverProfile(name = "files", version = "1")

class EndpointsTest : FunSpec({
    test("an endpoint is used the way a client uses it") {
        val gate = RecordingApprovals.approving()
        val served = endpoint(catalogOf { approvalGate = gate }, profile)

        val names = served.connected { connection ->
            textOf(connection.call(WRITE, given).getOrNull()) shouldBe WRITTEN
            val listed = connection.tools()
            val tools = listed.getOrNull().orEmpty()
            tools.map { tool -> tool.definition.name }
        }
        names shouldBe listOf(WRITE)
        gate.requests.single().arguments shouldBe given
        served.close()
    }

    test("an endpoint checks who calls") {
        val gate = RecordingApprovals.approving()
        val served = endpoint(catalogOf { approvalGate = gate }, profile) {
            security(SchemeUse(scheme = TOKENS, source = CredentialSource.Bearer))
        }
        val tokens = Authorizer { attempt ->
            val token = attempt.credential as? PresentedCredential.Token
            token?.let { found -> Authorization.Granted(principal(found.token.reveal())) } ?: Authorization.InvalidToken
        }

        served.connected(
            server = { authorizer(TOKENS, tokens) },
            headers = mapOf("Authorization" to "Bearer ada"),
        ) { connection -> textOf(connection.call(WRITE, given).getOrNull()) shouldBe WRITTEN }
        val caller = gate.requests.single().caller
        caller.principal?.id shouldBe "ada"
        served.connected(server = { authorizer(TOKENS, tokens) }) { connection ->
            val failure = connection.call(WRITE, given).failureOrNull()
            failure.shouldBeInstanceOf<RemoteFailure.LoginRequired>()
        }
        served.close()
    }

    test("an endpoint that answers for a host of its own is asked for it") {
        val served = endpoint(catalogOf(), profile) { hosts = setOf("mcp.example.com") }
        val name = served.connected { connection -> connection.open().getOrNull()?.name }
        name shouldBe "files"
        served.close()
    }

    test("a test that fails says so") {
        val served = endpoint(catalogOf(), profile)
        shouldThrow<IllegalStateException> { served.connected { error("not what was expected") } }
        served.close()
    }
})
