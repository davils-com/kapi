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

package com.davils.kapi.mcp.server.operation

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.operation.ArgumentPlace
import com.davils.kapi.mcp.operation.OperationTools
import com.davils.kapi.mcp.operation.operationTools
import com.davils.kapi.mcp.operation.operations
import com.davils.kapi.mcp.server.endpoint.endpoint
import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.BOB
import com.davils.kapi.mcp.server.fixture.HIDDEN_DETAIL
import com.davils.kapi.mcp.server.fixture.NO_CONTENT
import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.by
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.tokens
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.mount
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.runTestApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonObject

private const val NO: String = "false"

private const val IS_ERROR: String = "isError"

private const val OK: Int = 200

private const val PETSTORE: String = "petstore"

private const val COUNT: String = "count"

private const val LARGE: String = "large"

private const val OPEN: String = "open"

private const val FIND: String = "find"

private const val BROKEN: String = "broken"

private const val EMPTY: String = "empty"

private const val MISSING: String = "missing"

private const val SIZE: Int = 4_096

private fun needing(vararg scopes: String): List<List<SchemeUse>> =
    listOf(listOf(SchemeUse(scheme = PETSTORE, source = CredentialSource.Bearer, scopes = scopes.toSet())))

private fun operationOf(name: String, security: List<List<SchemeUse>>, text: () -> String): Operation =
    Operation(name = name, method = "GET", path = "/$name", security = security) { request ->
        val body = text().ifEmpty { """{"caller":"${request.principal?.id ?: "none"}"}""" }
        reply(OK) { bytes(MediaType.Json, body.encodeToByteString()) }
    }

private val routes: Routes = object : Routes {
    override val operations: List<Operation> = listOf(
        operationOf(COUNT, needing("pets:write")) { "" },
        operationOf(LARGE, needing("pets:read")) { "\"" + "x".repeat(SIZE) + "\"" },
        operationOf(OPEN, emptyList()) { "" },
        Operation(name = BROKEN, method = "GET", path = "/$BROKEN") { reply(OK) { events { error(HIDDEN_DETAIL) } } },
        Operation(name = EMPTY, method = "GET", path = "/$EMPTY") { reply(NO_CONTENT) },
        Operation(name = FIND, method = "GET", path = "/pets/{petId}") { request ->
            val body = """{"path":"${request.path}","id":"${request.pathParameters["petId"]}"}"""
            reply(OK) { bytes(MediaType.Json, body.encodeToByteString()) }
        },
    )
}

private val tools: OperationTools = operationTools(name = "pets", version = "1") {
    listOf(COUNT, LARGE, OPEN, BROKEN, EMPTY, MISSING).forEach { name ->
        tool(name = name, path = "/$name", request = apiCall(operation = name, method = "GET")) {
            description = "Counts."
            hints { isReadOnly = true }
            input(listOf("""{"type":"object"}"""))
        }
    }
    tool(name = FIND, path = "/pets/{petId}", request = apiCall(operation = FIND, method = "GET")) {
        description = "Finds one."
        hints { isReadOnly = true }
        argument("petId", ArgumentPlace.Path, ParameterFormat("petId", ParameterStyle.Simple, false))
        input(listOf("""{"type":"object","required":["petId"],"properties":{"petId":{"type":"string"}}}"""))
    }
}

private fun catalogWith(server: ApiServer, block: LocalCallerSettingsBuilder.() -> Unit): Catalog =
    catalogOf(contribution("p") { operations(tools, localCaller(server, routes, block)) })

private suspend fun serving(block: LocalCallerSettingsBuilder.() -> Unit, use: suspend (Visitor) -> Unit) {
    runTestApplication {
        application {
            val server = install(Kapi) { authorizer(TOKENS, tokens) }
            val served = endpoint(catalogWith(server, block), profile) { security(bearer()) }
            routing { mount(served) }
        }
        use(Visitor(client))
    }
}

private suspend fun installed(use: suspend (ApiServer) -> Unit) {
    val server = CompletableDeferred<ApiServer>()
    runTestApplication {
        application { server.complete(install(Kapi)) }
        startApplication()
        use(server.await())
    }
}

private suspend fun Visitor.outcomeOf(name: String, caller: String, arguments: String = "{}"): JsonObject {
    val message = stateless(method = "tools/call", params = """{"name":"p_$name","arguments":$arguments}""")
    return answerOf(ask(message) { by(caller) }).member("result")
}

class LocalCallerTest : FunSpec({
    test("an operation runs for the caller of the tool") {
        serving(block = { scheme(PETSTORE, via = TOKENS) }) { client ->
            val result = client.outcomeOf(name = COUNT, caller = ADA)
            result.text(IS_ERROR) shouldBe NO
            result.member("structuredContent") shouldBe objectOf("""{"caller":"ada"}""")
        }
    }

    test("an operation refuses a caller who lacks its scopes") {
        serving(block = { scheme(PETSTORE, via = TOKENS) }) { client ->
            val result = client.outcomeOf(name = COUNT, caller = BOB)
            result.text(IS_ERROR) shouldBe "true"
            result.toString() shouldContain "403"
            result.toString() shouldNotContain "pets:write"
        }
    }

    test("an operation with a scheme nobody mapped is refused, an open one is not") {
        serving(block = { }) { client ->
            client.outcomeOf(name = COUNT, caller = ADA).text(IS_ERROR) shouldBe "true"
            client.outcomeOf(name = OPEN, caller = ADA).text(IS_ERROR) shouldBe NO
        }
    }

    test("an argument in the path stays one segment") {
        serving(block = { }) { client ->
            val result = client.outcomeOf(name = FIND, caller = ADA, arguments = """{"petId":"../a b?c"}""")
            result.member("structuredContent") shouldBe
                objectOf("""{"path":"/pets/..%2Fa%20b%3Fc","id":"../a b?c"}""")
        }
    }

    test("an operation that breaks off or is not there fails without saying more") {
        serving(block = { }) { client ->
            listOf(BROKEN, MISSING).forEach { name ->
                val result = client.outcomeOf(name = name, caller = ADA)
                result.text(IS_ERROR) shouldBe "true"
                result.toString() shouldNotContain HIDDEN_DETAIL
            }
        }
    }

    test("an operation may answer with nothing") {
        serving(block = { }) { client -> client.outcomeOf(name = EMPTY, caller = ADA).text(IS_ERROR) shouldBe NO }
    }

    test("a call whose body is a stream is none a server can take twice") {
        val call = apiCall(operation = OPEN, method = "POST") {
            path("/$OPEN")
            upload(MediaType.Json, emptyFlow())
        }
        installed { server ->
            val exchange = localCaller(server, routes).execute(call)
            exchange.shouldBeInstanceOf<Exchange.Failed>()
        }
    }

    test("the settings of a caller have a bound and show no value") {
        installed { server ->
            shouldThrow<ValidationException> { localCaller(server, routes) { maxAnswerBytes = 0 } }
        }
        val settings = LocalCallerSettingsBuilder().build()
        settings.toString() shouldBe "LocalCallerSettings(schemes={}, maxAnswerBytes=1048576)"
    }

    test("an answer beyond the limit is not passed on") {
        val small: LocalCallerSettingsBuilder.() -> Unit = {
            scheme(PETSTORE, via = TOKENS)
            maxAnswerBytes = SIZE
        }
        serving(small) { client -> client.outcomeOf(name = LARGE, caller = ADA).text(IS_ERROR) shouldBe "true" }
        serving(block = { scheme(PETSTORE, via = TOKENS) }) { client ->
            client.outcomeOf(name = LARGE, caller = ADA).text(IS_ERROR) shouldBe NO
        }
    }
})
