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

package com.davils.kapi.spec.openapi.read

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.fixture.EMPTY_PATHS
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.petstoreUri
import com.davils.kapi.spec.openapi.fixture.readable
import com.davils.kapi.spec.openapi.fixture.reading
import com.davils.kapi.spec.openapi.fixture.yamlOf
import com.davils.kapi.spec.openapi.overlay.overlayHead
import com.davils.kapi.spec.openapi.overlay.overlayUri
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs

private const val REPETITIONS: Int = 30

private const val MESSAGE_LENGTH: Int = 1_100

private val names: List<String> = List(REPETITIONS) { index -> "p$index" }

private fun swaggerWith(mediaTypes: List<String>): List<String> = buildList {
    add("swagger: '2.0'")
    add("info: {title: Petstore, version: 1.0.0}")
    add("consumes: ${mediaTypes.map { name -> "application/$name" }}")
    add("paths:")
    add("  /pets:")
    add("    post:")
    add("      parameters:")
    val properties = names.joinToString { name -> "$name: {type: string}" }
    add("        - {in: body, name: pet, schema: {type: object, properties: {$properties}}}")
    add("      responses: {'204': {description: Done}}")
}

private val schemas: List<String> = head31 + listOf(EMPTY_PATHS, "components:", "  schemas:")

private const val PATTERN: String = "(a{99}){99}"

class WorkLimitsTest : FunSpec({
    context("a document of Swagger 2.0 whose body is repeated for every media type") {
        test("stops at the nodes the upgrade may add") {
            val reading = reading(swaggerWith(names)) { limits { maximumAliasExpansion = 1 } }

            reading.shouldBeInstanceOf<Reading.Malformed>()
            reading.codes() shouldContain DiagnosticCodes.LIMIT_NODES
        }

        test("is upgraded when it names a few") {
            val reading = reading(swaggerWith(names.take(2))) { limits { maximumAliasExpansion = 1 } }

            reading.codes() shouldNotContain DiagnosticCodes.LIMIT_NODES
        }

        test("stops at the nodes a document may have") {
            val reading = reading(swaggerWith(names)) { limits { maximumNodes = 400 } }

            reading.codes() shouldContain DiagnosticCodes.LIMIT_NODES
        }
    }

    context("a document that repeats a long text through an alias") {
        test("ends the reading with a finding") {
            val reference = "#/components/schemas/" + "a".repeat(n = 2_000)
            val properties = names.map { name -> "        $name: *long" }
            val lines = listOf(
                "    Pet:",
                "      properties:",
                $$"        first: &long {$ref: '$$reference'}",
            )

            val reading = reading(schemas + lines + properties) { limits { maximumAliasExpansion = 100 } }

            reading.codes() shouldContain DiagnosticCodes.LIMIT_NODES
        }
    }

    context("the patterns of a document") {
        test("share one budget") {
            val written = names.map { name -> "    $name: {type: string, pattern: '$name$PATTERN'}" }

            val reading = reading(schemas + written) {
                limits { maximumAliasExpansion = 1 }
            }

            reading.shouldBeInstanceOf<Reading.Invalid>()
            reading.codes() shouldContain DiagnosticCodes.LIMIT_NODES
        }
    }

    context("the actions of all overlays of a reading") {
        test("share one budget") {
            val action = "  - {target: '$..[?$..q]', remove: true}"
            val overlay = Source.Text(yamlOf(overlayHead + List(REPETITIONS) { action }), overlayUri)
            val document = Source.Text(yamlOf(head31 + EMPTY_PATHS + "x-names: $names"), petstoreUri)
            val reader = OpenApi.reader { limits { maximumAliasExpansion = 1 } }

            val single = reader.read(document, listOf(Source.Text(yamlOf(overlayHead + action), overlayUri)))
            val reading = reader.read(document, listOf(overlay, overlay))

            single.codes() shouldNotContain DiagnosticCodes.LIMIT_NODES
            reading.codes() shouldContain DiagnosticCodes.LIMIT_NODES
        }
    }

    context("a target of a reference") {
        test("is the element that was read at its place") {
            val lines = listOf("    Pet: {type: object}", $$"    Owner: {$ref: '#/components/schemas/Pet'}")

            val document = reading(schemas + lines).readable()

            val target = Target(petstoreUri, JsonPointer.of("components", "schemas", "Pet"))
            val declared = document.components
                .shouldNotBeNull()
                .schemas
            document.targets[target] shouldBeSameInstanceAs declared["Pet"]
        }
    }

    context("a finding about a long text") {
        test("holds a part of it and its length") {
            val parameter = "    X: {name: x, in: '${"a".repeat(n = 3_000)}', schema: {}}"

            val reading = reading(head31 + EMPTY_PATHS + "components:" + "  parameters:" + parameter)

            val misplaced = reading.diagnostics.first { finding -> finding.code == DiagnosticCodes.PARAMETER_LOCATION }
            misplaced.message.length shouldBeLessThan MESSAGE_LENGTH
            misplaced.message shouldContain "aaa… (3"
            misplaced.message shouldEndWith " characters)"
        }
    }
})
