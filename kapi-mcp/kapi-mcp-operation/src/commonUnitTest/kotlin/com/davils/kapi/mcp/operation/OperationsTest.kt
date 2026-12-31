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

package com.davils.kapi.mcp.operation

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kapi.mcp.operation.fixture.CREATE_PET
import com.davils.kapi.mcp.operation.fixture.FIND_PETS
import com.davils.kapi.mcp.operation.fixture.GET_PET
import com.davils.kapi.mcp.operation.fixture.GRADE_PET
import com.davils.kapi.mcp.operation.fixture.JSON_TYPE
import com.davils.kapi.mcp.operation.fixture.LIST_PETS
import com.davils.kapi.mcp.operation.fixture.NO_CONTENT
import com.davils.kapi.mcp.operation.fixture.OPEN_HOURS
import com.davils.kapi.mcp.operation.fixture.PET_FILE
import com.davils.kapi.mcp.operation.fixture.Pets
import com.davils.kapi.mcp.operation.fixture.answer
import com.davils.kapi.mcp.operation.fixture.objectOf
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.runtime.client.apiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf

private const val NAMESPACE: String = "pets"

private val toolNames: List<String> = listOf(GET_PET, LIST_PETS, CREATE_PET, GRADE_PET, FIND_PETS)

private const val KEY: String = "k1"

private fun petsOf(configure: OperationsBuilder.() -> Unit = {}): Contribution =
    contribution(NAMESPACE) { operations(Pets.tools, { answer(NO_CONTENT) }, configure) }

class OperationsTest : FunSpec({
    test("a contribution holds the tools, the resources and the templates of an API") {
        val pets = petsOf()
        val created = pets.tools.first { tool -> tool.definition.name == CREATE_PET }.definition

        pets.tools.map { tool: Tool -> tool.definition.name } shouldContainExactly toolNames
        pets.resources.map { resource: Resource -> resource.definition.name } shouldContainExactly listOf(OPEN_HOURS)
        pets.templates.map { template: ResourceTemplate -> template.definition.name } shouldContainExactly
            listOf(PET_FILE)
        created.isApprovalRequired shouldBe true
        created.input shouldBe Pets.tools[CREATE_PET]?.input
    }

    test("only the selected ones are contributed") {
        val pets = petsOf { select { tool -> tool.hints.isReadOnly && tool.uri == null } }

        pets.tools.map { tool: Tool -> tool.definition.name } shouldContainExactly listOf(GET_PET)
        pets.resources.shouldBeEmpty()
        pets.templates.shouldBeEmpty()
    }

    test("an operation that changes something reaches the API only with an approval") {
        val calls = mutableListOf<Call>()
        val caller = OperationCaller { call ->
            calls += call
            answer(NO_CONTENT)
        }
        val catalog = catalog(jsonSchemas())
        catalog.add(contribution(NAMESPACE) { operations(Pets.tools, caller) })

        catalog.call("pets_createPet", objectOf("{}")).shouldBeInstanceOf<CallOutcome.Refused>()
        catalog.call("pets_listPets", objectOf("{}")).shouldBeInstanceOf<CallOutcome.Refused>()
        calls.shouldBeEmpty()
    }

    test("a client calls the API with its own credentials") {
        val seen = mutableListOf<String?>()
        val responder: MockRequestHandler = { request ->
            seen += request.headers["X-Key"]
            respond("""{"id": 7}""", headers = headersOf(name = HttpHeaders.ContentType, value = JSON_TYPE))
        }
        val outcome = HttpClient(MockEngine(responder)) { followRedirects = false }.use { http ->
            val client = apiClient(http) {
                baseUrl = "https://api.example.com"
                credentials = credentials { scheme("key") { Secret(KEY) } }
            }
            val catalog = catalog(jsonSchemas())
            catalog.add(contribution(NAMESPACE) { operations(Pets.tools, client) })
            catalog.call("pets_getPet", objectOf("""{"petId": 7}"""))
        }

        outcome.shouldBeInstanceOf<CallOutcome.Answered<*>>()
        seen shouldContainExactly listOf(KEY)
    }
})
