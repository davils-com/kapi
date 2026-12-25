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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.fixture.LIST_PETS
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.clientGenerationOf
import com.davils.kapi.codegen.core.fixture.clientOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.parameters
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.codegen.core.fixture.serverOf
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val FILES: String = "servers: [{url: 'https://files.example.com'}]"

private const val TYPES: String = "content: {text/csv: {schema: {type: string}}, application/json: {}, text/plain: {}}"

private const val SERVICE: String = "PetstoreDefaultService"

private val untokened: List<String> = listOf(
    "name: 'X Tenant', in: header, schema: {type: string}",
    "name: 'X-Tenant:', in: header, schema: {type: string}",
    "name: 'X Tenant', in: cookie, schema: {type: string}",
)

private fun pointers(found: List<Diagnostic>): List<String> = found.map { diagnostic ->
    val pointer = diagnostic.location?.run { pointer.text }
    pointer.orEmpty().substringAfterLast("content/")
}

class OmissionTest : FunSpec({
    context("the media types of a body") {
        test("are reported when the generated code leaves them out, each where it stands") {
            val requested = clientGenerationOf(get(LIST_PETS, "requestBody: {$TYPES}"))
            val answered = clientGenerationOf(responses("'200': {description: ok, $TYPES}"))

            listOf(requested, answered).forEach { generation ->
                generation.codes().distinct() shouldBe listOf(CodegenCodes.MEDIA_TYPE_OMITTED)
                pointers(generation.diagnostics) shouldBe listOf("text~1csv", "text~1plain")
            }
        }

        test("are reported for a server that writes the first of several, not for a client that reads them all") {
            val binary = "{schema: {type: string, format: binary}}"
            val lines = responses("'200': {description: ok, content: {image/png: $binary, image/gif: $binary}}")

            serverGenerationOf(lines).codes() shouldBe listOf(CodegenCodes.MEDIA_TYPE_OMITTED)
            clientGenerationOf(lines).diagnostics.shouldBeEmpty()
        }
    }

    context("the servers of an operation") {
        listOf(
            get(LIST_PETS, FILES),
            paths("/pets: {$FILES, get: {$LIST_PETS, $OK}}"),
        ).forEach { lines ->
            test("are reported for a client, which calls it like every other: ${lines.last().take(FILES.length)}") {
                clientGenerationOf(lines).codes() shouldBe listOf(CodegenCodes.OPERATION_SERVER)
                serverGenerationOf(lines).diagnostics.shouldBeEmpty()
            }
        }

        test("are none of their own when they are those of the document") {
            clientGenerationOf(listOf(FILES) + get(LIST_PETS, FILES)).diagnostics.shouldBeEmpty()
            clientGenerationOf(get(LIST_PETS, "servers: [{url: /}]")).diagnostics.shouldBeEmpty()
        }
    }

    context("a parameter") {
        test("names its default in the documentation of the client and of the service, unless it is required") {
            val lines = parameters(
                "name: limit, in: query, schema: {type: integer, default: 20}",
                "name: sort, in: query, schema: {type: string, default: name}",
                "name: page, in: query, required: true, schema: {type: integer, default: 1}",
            )
            val documented = """where the document declares a default: limit = 20, sort = "name"."""

            clientOf(lines) shouldContain documented
            serverOf(lines, SERVICE) shouldContain documented
            serverOf(parameters("name: limit, in: query, schema: {type: integer}"), SERVICE) shouldNotContain "default:"
        }

        test("is reported when it may be empty and its type has no empty text") {
            val empty = "in: query, allowEmptyValue: true"

            clientGenerationOf(parameters("name: a, $empty, schema: {type: boolean}")).codes() shouldBe
                listOf(CodegenCodes.PARAMETER_EMPTY_VALUE)
            clientGenerationOf(parameters("name: a, $empty, schema: {type: string}")).diagnostics.shouldBeEmpty()
        }

        untokened.forEach { parameter ->
            test("is refused when no header or cookie can have its name: $parameter") {
                clientGenerationOf(parameters(parameter)).codes() shouldBe listOf(CodegenCodes.OPERATION_UNSUPPORTED)
            }
        }
    }
})
