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

package com.davils.kapi.spec.openapi.read

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.fixture.EMPTY_PATHS
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.reading
import com.davils.kapi.spec.openapi.fixture.readingWith
import com.davils.kapi.spec.openapi.fixture.yamlOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private val part: DocumentUri = DocumentUri("memory:/api/part.yaml")

private val responses: List<String> = listOf(
    "get:",
    "  responses:",
    "    200: {description: First}",
    "    '200': {description: Second}",
)

private val merging: List<String> = listOf(
    EMPTY_PATHS,
    "components:",
    "  schemas:",
    "    A: {<<: {type: string}}",
)

class SourceKeyTest : FunSpec({
    context("keys that differ only in their type") {
        test("are reported in a document a reference names") {
            val lines = head31 + listOf("paths:", $$"  /a: {$ref: 'part.yaml'}")

            val diagnostic = readingWith(mapOf(part to yamlOf(responses)), lines).diagnostics.single()

            diagnostic.code shouldBe DiagnosticCodes.SOURCE_KEY_DUPLICATE
            diagnostic.message shouldContain "200"
            diagnostic.location?.document shouldBe part
            diagnostic.location?.run { pointer.text } shouldBe "/get/responses/200"
        }

        test("are reported in the root document and in a free value") {
            val codes = listOf(DiagnosticCodes.SOURCE_KEY_DUPLICATE)
            val paths = listOf("paths:", "  /a:") + responses.map { line -> "    $line" }

            reading(head31 + paths).codes() shouldBe codes
            reading(head31 + listOf(EMPTY_PATHS, "x-values: [{1: a, '1': b}]")).codes() shouldBe codes
        }

        test("are no problem in different mappings") {
            val lines = listOf(EMPTY_PATHS, "x-values: [{1: a}, {'1': b}, {1: a, '2': b}]")

            reading(head31 + lines).codes() shouldBe emptyList()
        }
    }

    test("a declared version of YAML does not accept merge keys") {
        listOf("1.1", "1.2").forEach { version ->
            val lines = listOf("%YAML $version", "---") + head31 + merging

            reading(lines).codes() shouldBe listOf(DiagnosticCodes.SOURCE_MERGE_KEY)
            reading(lines) { hasMergeKeys = true }.codes() shouldBe emptyList()
        }
    }
})
