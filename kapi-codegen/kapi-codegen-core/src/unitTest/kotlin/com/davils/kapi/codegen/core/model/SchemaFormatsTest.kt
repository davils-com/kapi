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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.fixture.LIST_PETS
import com.davils.kapi.codegen.core.fixture.clientGenerationOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.kotlinOf
import com.davils.kapi.codegen.core.fixture.pet
import com.davils.kapi.codegen.core.fixture.schemas
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private val held: List<String> = listOf(
    "{type: string, format: date-time}",
    "{type: string, format: byte}",
    "{type: string, format: binary}",
    "{type: string, format: password}",
    "{type: integer, format: int64}",
    "{type: integer, format: uint64}",
    "{type: number, format: float}",
    "{type: number, format: double}",
)

private val unheld: List<String> = listOf(
    "{type: string, format: uuid}",
    "{type: string, format: date}",
    "{type: string, format: uri}",
    "{type: string, format: typo}",
    "{type: number, format: decimal}",
    "{type: number, format: int32}",
    "{type: array, items: {type: string, format: email}}",
)

private val ranges: Map<String, Pair<String, String>> = mapOf(
    "int8" to ("-128" to "127"),
    "int16" to ("-32768" to "32767"),
    "uint8" to ("0" to "255"),
    "uint16" to ("0" to "65535"),
    "uint32" to ("0" to "4294967295"),
    "double-int" to ("-9007199254740991" to "9007199254740991"),
)

private suspend fun messagesOf(schema: String): List<String> =
    generationOf(schemas(pet("a: $schema"))).diagnostics.map { diagnostic -> diagnostic.message }

class SchemaFormatsTest : FunSpec({
    context("a format the generated code does not check") {
        unheld.forEach { schema ->
            test("is reported: $schema") {
                generationOf(schemas(pet("a: $schema"))).codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED)
            }
        }

        test("is reported beside a reference and for a body of text") {
            val linked = $$"Id: {type: string}, Pet: {type: object, properties: {a: {$ref: '#/components/schemas/Id'"
            val lines = listOf("components: {schemas: {$linked, format: uuid}}}}}")
            val body = "requestBody: {required: true, content: {text/plain: {schema: {type: string, format: uuid}}}}"

            generationOf(lines).codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED)
            clientGenerationOf(get(LIST_PETS, body)).codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED)
        }

        test("names an exact type as the way out for a decimal, which becomes a rounded Double") {
            messagesOf("{type: number, format: decimal}").single() shouldContain "name an exact type with x-kapi-type"
            messagesOf("{type: string, format: decimal}").single() shouldNotContain "x-kapi-type"
        }

        test("is not reported for a type of the application, which checks itself") {
            messagesOf("{type: string, format: uuid, x-kapi-type: kotlin.uuid.Uuid}").shouldBeEmpty()
        }
    }

    context("a format the generated code checks") {
        held.forEach { schema ->
            test("is not reported: $schema") {
                messagesOf(schema).shouldBeEmpty()
            }
        }

        ranges.forEach { [format, range] ->
            test("is the range of its numbers: $format") {
                val [least, most] = range
                val kotlin = kotlinOf(pet("a: {type: integer, format: $format}")).replace(oldValue = "_", newValue = "")

                messagesOf("{type: integer, format: $format}").shouldBeEmpty()
                kotlin shouldContain "public val a: Long?"
                kotlin shouldContain "if (a < ${least}L) fail(::a, \"must be at least $least\""
                kotlin shouldContain "if (a > ${most}L) fail(::a, \"must be at most $most\""
            }
        }

        test("is the limit where the schema allows more than the format or limits one end alone") {
            val wide = kotlinOf(pet("a: {type: integer, format: uint8, minimum: -5, maximum: 300}"))
            val low = kotlinOf(pet("a: {type: integer, format: uint8, maximum: 3}"))
            val high = kotlinOf(pet("a: {type: integer, format: uint8, minimum: 3}"))

            val least = "if (a < 0L)"
            val most = "if (a > 255L)"
            wide shouldContain least
            wide shouldContain most
            low shouldContain least
            low shouldNotContain most
            high shouldContain most
            high shouldNotContain least
        }

        test("adds no limit to a stricter one of the schema") {
            val kotlin = kotlinOf(pet("a: {type: integer, format: uint8, minimum: 1, maximum: 9}"))

            kotlin shouldContain "if (a < 1L)"
            kotlin shouldContain "if (a > 9L)"
            kotlin shouldNotContain "0L"
            kotlin shouldNotContain "255"
        }
    }
})
