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

import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.reading
import com.davils.kapi.spec.openapi.fixture.schema
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val EMPTY: String = "x-base: &base {}"

private const val SHARED: String = "x-base: &base {items: {type: string}}"

private const val PROPERTIES: String =
    "components: {schemas: {Page: {properties: {<<: *base, total: {type: integer}}}}}"

private const val NO_PATHS: String = "paths: {}"

private fun response(fields: String): String = "paths: {/pets: {get: {responses: {'200': {description: OK, $fields}}}}}"

private fun component(section: String): String = "components: {$section: {<<: *base}}"

private val tables: List<String> = listOf(
    "components: {schemas: {A: {properties: {<<: *base}}}}",
    "components: {schemas: {A: {patternProperties: {<<: *base}}}}",
    $$"components: {schemas: {A: {$defs: {<<: *base}}}}",
    "components: {schemas: {A: {dependentSchemas: {<<: *base}}}}",
    "components: {schemas: {A: {dependentRequired: {<<: *base}}}}",
    "components: {schemas: {A: {discriminator: {propertyName: a, mapping: {<<: *base}}}}}",
    component("schemas"),
    component("headers"),
    component("securitySchemes"),
    response("headers: {<<: *base}"),
    response("content: {<<: *base}"),
    response("links: {<<: *base}"),
    "paths: {<<: *base}",
    "paths: {/pets: {get: {responses: {'200': {description: OK}, <<: *base}}}}",
    "webhooks: {<<: *base}",
    "security: [{<<: *base}]",
)

class MergeKeyTest : FunSpec({
    context("a merge key the reader was not told to accept") {
        tables.forEach { table ->
            test("is reported in a table of names: $table") {
                val sections = listOf(EMPTY, table) + NO_PATHS.takeUnless { table.startsWith("paths:") }

                reading(head31 + sections.filterNotNull()).codes() shouldBe listOf(DiagnosticCodes.SOURCE_MERGE_KEY)
            }
        }

        test("is a name like any other when it is quoted") {
            val quoted = PROPERTIES.replace(oldValue = "<<: *base", newValue = "'<<': {type: string}")
            val document = reading(head31 + listOf(NO_PATHS, quoted)).document()
            val page = document.schema("Page")

            page.properties.keys shouldBe setOf("<<", "total")
        }
    }

    context("a merge key the reader accepts") {
        test("brings in the names it refers to") {
            val reading = reading(head31 + listOf(SHARED, NO_PATHS, PROPERTIES)) { hasMergeKeys = true }

            val page = reading.document().schema("Page")

            page.properties.keys shouldBe setOf("items", "total")
        }
    }
})
