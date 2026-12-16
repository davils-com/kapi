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
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.LIST_PETS
import com.davils.kapi.codegen.core.fixture.clientGenerationOf
import com.davils.kapi.codegen.core.fixture.clientOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.schema
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.codegen.core.fixture.serverOf
import com.davils.kore.core.validation.violation.Severity
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val EVENTS: String =
    "responses: {'200': {description: ok, content: {text/event-stream: {schema: {type: string}}}}}"

private const val STREAMING: String = "isStreaming = true"

private fun marked(value: String): List<String> = get(LIST_PETS, "x-kapi-criticality: $value")

private fun watched(vararg fields: String): List<String> {
    val parts = buildList {
        add("operationId: watchPets")
        addAll(fields)
        add(EVENTS)
    }
    val watch = parts.joinToString()
    return paths(
        "/pets: {get: {$LIST_PETS, x-kapi-criticality: critical, responses: {'200': {description: ok}}}}",
        "/pets/events: {get: {$watch}}",
    )
}

private val hostile: List<String> = listOf(
    "Critical",
    "CRITICAL",
    "CriticalPlus",
    "' critical'",
    "'critical '",
    "critical_plus",
    "'critical​'",
    "'сritical'",
    "''",
    "sheddable-plusxx",
    "sheddable-plus-xx",
    "1",
    "true",
    "~",
    "[critical]",
    "{level: critical}",
)

class CriticalityPlannerTest : FunSpec({
    context("the criticality of an operation") {
        test("is carried by the generated server and client as the constant of Kore") {
            val levels = mapOf(
                "critical-plus" to "CriticalPlus",
                "critical" to "Critical",
                "sheddable-plus" to "SheddablePlus",
                "sheddable" to "Sheddable",
            )
            levels.forEach { [token, constant] ->
                serverOf(marked(token)) shouldContain "criticality = Criticality.$constant,"
                clientOf(marked(token)) shouldContain "criticality = Criticality.$constant"
            }
        }

        test("is absent where the document declares none") {
            serverOf(get(LIST_PETS)) shouldNotContain "criticality"
            clientOf(get(LIST_PETS)) shouldNotContain "criticality"
        }

        test("is refused with a located diagnostic for every value that is not exactly a token") {
            hostile.forEach { value ->
                val generation = serverGenerationOf(marked(value))
                val diagnostic = generation.diagnostics.single()

                generation.codes() shouldBe listOf(CodegenCodes.EXTENSION_VALUE)
                diagnostic.message shouldContain "critical-plus, critical, sheddable-plus and sheddable"
                diagnostic.location
                    .shouldNotBeNull()
                    .pointer
                    .toString() shouldContain "x-kapi-criticality"
            }
        }

        test("is refused on a schema") {
            serverGenerationOf(schema("x-kapi-criticality: critical")).codes() shouldBe
                listOf(CodegenCodes.EXTENSION_SITE)
        }
    }

    context("an operation that streams") {
        test("is marked as streaming, with or without a criticality anywhere in the document") {
            val alone = paths("/pets/events: {get: {operationId: watchPets, $EVENTS}}")

            serverOf(alone) shouldContain STREAMING
            serverOf(watched("x-kapi-criticality: sheddable")) shouldContain STREAMING
            serverOf(get(LIST_PETS)) shouldNotContain STREAMING
        }

        test("is warned about without a criticality once another operation of the document declares one") {
            val generation = serverGenerationOf(watched())
            val diagnostic = generation.diagnostics.single()

            generation.shouldBeInstanceOf<Generation.Generated>()
            generation.codes() shouldBe listOf(CodegenCodes.CRITICALITY_MISSING)
            diagnostic.severity shouldBe Severity.Warning
            diagnostic.message shouldContain "watchPets"
            diagnostic.location
                .shouldNotBeNull()
                .pointer
                .toString() shouldContain "events"
            serverGenerationOf(watched("x-kapi-criticality: sheddable")).diagnostics.shouldBeEmpty()
        }

        test("includes an operation that switches the protocol") {
            val bytes = "{'101': {description: switched, content: {application/vnd.docker.raw-stream: " +
                "{x-kapi-stream: bytes}}}}"
            val upgraded = paths(
                "/pets: {get: {$LIST_PETS, x-kapi-criticality: critical, responses: {'200': {description: ok}}}}",
                "/pets/tunnel: {post: {operationId: tunnel, x-kapi-upgrade: pets-v1, responses: $bytes}}",
            )

            clientGenerationOf(upgraded).codes() shouldBe listOf(CodegenCodes.CRITICALITY_MISSING)
        }
    }
})
