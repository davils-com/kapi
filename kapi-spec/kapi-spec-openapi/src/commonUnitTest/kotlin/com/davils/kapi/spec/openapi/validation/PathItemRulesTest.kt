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

package com.davils.kapi.spec.openapi.validation

import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.path
import com.davils.kapi.spec.openapi.fixture.readable
import com.davils.kapi.spec.openapi.fixture.reading
import com.davils.kapi.spec.openapi.fixture.reading31
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.path.Method
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.validation.violation.Severity
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val PATHS: String = "paths:"

private const val FINE: String = "responses: {'200': {description: Fine}}"

private const val ID: String = "{name: id, in: path, required: true, schema: {type: string}}"

private const val PET: String = "/pets/{id}"

private val components: List<String> = listOf("components:", "  pathItems:")

private suspend fun readingOf(path: String, vararg items: String): Reading {
    val declared = items.map { item -> "    $item" }
    return reading31(listOf(PATHS, "  $path") + components + declared)
}

class PathItemRulesTest : FunSpec({
    context("a path item with a reference") {
        test("holds the operations, parameters and servers of every path item it leads to and those beside it") {
            val reading = readingOf(
                $$"/pets/{id}: {$ref: '#/components/pathItems/First', post: {$$FINE}}",
                $$"First: {$ref: '#/components/pathItems/Second', parameters: [$$ID], delete: {$$FINE}}",
                "Second: {summary: A pet, servers: [{url: /v2}], get: {$FINE}, x-owner: pets}",
            )
            val document = reading.readable()
            val item = document.path(PET)
            val resolved = document.resolve(item)
            val parameters = resolved.parameters.mapNotNull { parameter -> document.resolve(parameter) }

            reading.diagnostics.shouldBeEmpty()
            resolved.operations.keys.toList() shouldBe listOf(Method.Get, Method.Post, Method.Delete)
            parameters.map(Parameter::name) shouldBe listOf("id")
            resolved.servers.map { server -> server.url } shouldBe listOf("/v2")
            resolved.summary shouldBe "A pet"
            resolved.extensions.entries.size shouldBe 1
            resolved.location shouldBe item.location
            resolved.reference.shouldBeNull()
        }

        test("keeps what stands beside the reference and leaves out nothing it cannot resolve") {
            val missing = $$"{$ref: '#/components/parameters/Missing'}"
            val own = "summary: Own, description: Own, servers: [{url: /own}]"
            val shared = "summary: A pet, description: Any, servers: [{url: /v2}]"
            val reading = readingOf(
                $$"/pets/{id}: {$ref: '#/components/pathItems/Pet', $$own}",
                "Pet: {$shared, parameters: [$ID, $missing], get: {$FINE}}",
            )
            val document = reading.readable()
            val resolved = document.resolve(document.path(PET))

            resolved.summary shouldBe "Own"
            resolved.description shouldBe "Own"
            resolved.servers.map { server -> server.url } shouldBe listOf("/own")
            resolved.parameters.size shouldBe 2
        }

        test("needs the path parameters its operations do not declare, at the operation behind the reference") {
            val reading = readingOf($$"/pets/{id}: {$ref: '#/components/pathItems/Pet'}", "Pet: {get: {$FINE}}")
            val location = reading.diagnostics
                .single()
                .location
                .shouldNotBeNull()

            reading.codes() shouldBe listOf(DiagnosticCodes.PATH_PARAMETER_UNDECLARED)
            location.pointer.toString() shouldBe "/components/pathItems/Pet/get"
        }

        test("is a warning when a field stands beside the reference and in its target, and keeps the one beside it") {
            val reading = readingOf(
                $$"/pets/{id}: {$ref: '#/components/pathItems/Pet', parameters: [$$ID], get: {summary: Own, $$FINE}}",
                "Pet: {parameters: [$ID], get: {summary: Behind, $FINE}}",
            )
            val document = reading.readable()
            val resolved = document.resolve(document.path(PET))
            val severities = reading.diagnostics.map { diagnostic -> diagnostic.severity }

            reading.codes().toSet() shouldBe setOf(DiagnosticCodes.PATH_REFERENCE_CONFLICT)
            severities shouldBe listOf(Severity.Warning, Severity.Warning)
            resolved.operations.getValue(Method.Get).summary shouldBe "Own"
            resolved.parameters.size shouldBe 1
        }
    }

    context("a chain of path items") {
        test("is an error when it leads back to itself") {
            val reading = readingOf(
                $$"/pets: {$ref: '#/components/pathItems/First'}",
                $$"First: {$ref: '#/components/pathItems/Second'}",
                $$"Second: {$ref: '#/components/pathItems/First'}",
            )

            reading.codes().toSet() shouldBe setOf(DiagnosticCodes.REFERENCE_CYCLE)
        }

        test("is an error when it is longer than a reading follows") {
            val lines = listOf(
                PATHS,
                $$"  /pets: {$ref: '#/components/pathItems/First'}",
                "components:",
                "  pathItems:",
                $$"    First: {$ref: '#/components/pathItems/Second'}",
                "    Second: {get: {$FINE}}",
            )
            val reading = reading(head31 + lines) { limits { maximumReferenceHops = 1 } }

            reading.codes() shouldBe listOf(DiagnosticCodes.REFERENCE_CHAIN_TOO_LONG)
            reading.diagnostics.single().message shouldContain "more references"
        }
    }
})
