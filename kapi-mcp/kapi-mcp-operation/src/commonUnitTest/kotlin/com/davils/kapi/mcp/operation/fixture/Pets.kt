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

package com.davils.kapi.mcp.operation.fixture

import com.davils.kapi.mcp.operation.ArgumentPlace
import com.davils.kapi.mcp.operation.OperationTools
import com.davils.kapi.mcp.operation.OperationToolsBuilder
import com.davils.kapi.mcp.operation.operationTools
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle

const val GET_PET: String = "getPet"

const val LIST_PETS: String = "listPets"

const val CREATE_PET: String = "createPet"

const val GRADE_PET: String = "gradePet"

const val FIND_PETS: String = "findPets"

const val PET_FILE: String = "petFile"

const val OPEN_HOURS: String = "openHours"

private const val PET_PATH: String = "/pets/{petId}"

private const val PETS_PATH: String = "/pets"

private const val PET_ID: String = "petId"

private const val LIMIT: String = "limit"

private const val BODY: String = "body"

private const val ANY_OBJECT: String = """{"type":"object"}"""

private const val DEFINITIONS: String =
    $$"""{"input":{"Pet":{"type":"object","required":["name"],"properties":{"name":{"type":"string"}}}},"output":{""" +
        $$""""Pet":{"type":"object","required":["id"],"properties":{"id":{"type":"integer"}}}}}"""

private const val PET_REFERENCE: String = $$"""{"type":"object","$ref":"#/$defs/Pet"}"""

private fun OperationToolsBuilder.getPet() {
    val request = apiCall(operation = GET_PET, method = "GET") {
        accept(MediaRange.of("application/json"))
        security(listOf(SecurityUse("key", CredentialPlacement.Header("X-Key"))))
    }
    tool(name = GET_PET, path = PET_PATH, request = request) {
        title = "Find a pet"
        description = "Returns one pet."
        hints { isReadOnly = true }
        argument(PET_ID, ArgumentPlace.Path, ParameterFormat(PET_ID, ParameterStyle.Simple, false))
        input(listOf("""{"type":"object","required":["petId"],"properties":{"petId":""", """{"type":"integer"}}}"""))
        output(parts = listOf(PET_REFERENCE), definitions = listOf("Pet"))
    }
}

private fun OperationToolsBuilder.listPets() {
    tool(name = LIST_PETS, path = PETS_PATH, request = apiCall(operation = LIST_PETS, method = "GET")) {
        isWrapped = true
        argument("tags", ArgumentPlace.Query, ParameterFormat("tags", ParameterStyle.Form, false))
        argument("filter", ArgumentPlace.Query, ParameterFormat("filter", ParameterStyle.DeepObject, true))
        argument("trace", ArgumentPlace.Header, ParameterFormat("X-Trace", ParameterStyle.Simple, false))
        argument("session", ArgumentPlace.Cookie, ParameterFormat("session", ParameterStyle.Form, true))
        argument(LIMIT, ArgumentPlace.Query, ParameterFormat(LIMIT, ParameterStyle.Form, true))
        fixed(name = LIMIT, value = "20")
        input(listOf(ANY_OBJECT))
        output(listOf("""{"type":"object","properties":{"result":{"type":"array"}},"required":["result"]}"""))
    }
}

private fun OperationToolsBuilder.createPet() {
    tool(name = CREATE_PET, path = PETS_PATH, request = apiCall(operation = CREATE_PET, method = "POST")) {
        isApprovalRequired = true
        jsonBody(BODY, MediaType.Json)
        input(
            parts = listOf($$"""{"type":"object","properties":{"body":{"$ref":"#/$defs/Pet"}}}"""),
            definitions = listOf("Pet"),
        )
    }
}

private fun OperationToolsBuilder.gradePet() {
    tool(name = GRADE_PET, path = "/pets/{petId}/grade", request = apiCall(operation = GRADE_PET, method = "POST")) {
        argument(PET_ID, ArgumentPlace.Path, ParameterFormat(PET_ID, ParameterStyle.Simple, false))
        formBody(BODY, listOf("details"))
        input(listOf(ANY_OBJECT))
    }
}

private fun OperationToolsBuilder.findPets() {
    tool(name = FIND_PETS, path = "/search", request = apiCall(operation = FIND_PETS, method = "QUERY")) {
        argument("query", ArgumentPlace.QueryText, ParameterFormat("query", ParameterStyle.Form, true))
        input(listOf(ANY_OBJECT))
    }
}

private fun OperationToolsBuilder.petFile() {
    tool(name = PET_FILE, path = PET_PATH, request = apiCall(operation = PET_FILE, method = "GET")) {
        title = "A pet"
        uri = "pets://{petId}"
        mediaType = "application/json"
        argument(PET_ID, ArgumentPlace.Path, ParameterFormat(PET_ID, ParameterStyle.Simple, false))
    }
}

private fun OperationToolsBuilder.openHours() {
    tool(name = OPEN_HOURS, path = "/hours", request = apiCall(operation = OPEN_HOURS, method = "GET")) {
        uri = "pets://hours"
        mediaType = "text/plain"
    }
}

object Pets {
    val tools: OperationTools = operationTools(name = "Petstore", version = "1.4.0") {
        definitions { listOf(DEFINITIONS) }
        getPet()
        listPets()
        createPet()
        gradePet()
        findPets()
        petFile()
        openHours()
    }
}
