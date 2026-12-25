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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.get
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val COMPONENTS: String = "components"
private const val EXTENSION: String = "{type: string, x-nullable: true}"
private const val REFERENCE: String = $$"$ref"
private const val PATH: String = "/pets"

class ExtensionNamesTest : FunSpec({
    context("a name that starts with x- in a table of free names") {
        test("is translated like the same name in another spelling") {
            listOf("x-next", "X-Next").forEach { name ->
                withClue(name) {
                    val root = upgraded(
                        "produces: [text/plain]",
                        "definitions:",
                        "  $name: {properties: {$name: $EXTENSION, other: {$REFERENCE: '#/definitions/$name'}}}",
                        "parameters: {$name: {name: tenant, in: header, type: string}}",
                        "responses:",
                        "  $name: {description: ok, schema: {type: file}, headers: {$name: {type: integer}}}",
                        "securityDefinitions: {$name: {type: basic}}",
                        "paths: {}",
                    ).root[COMPONENTS]

                    root["schemas"][name] shouldBe nodeOf(
                        "properties:",
                        "  $name: {type: [string, 'null']}",
                        "  other: {$REFERENCE: '#/components/schemas/$name'}",
                    )
                    root["parameters"][name] shouldBe nodeOf("{name: tenant, in: header, schema: {type: string}}")
                    root["responses"][name] shouldBe nodeOf(
                        "description: ok",
                        "headers: {$name: {schema: {type: integer}}}",
                        "content: {text/plain: {schema: {type: string, format: binary}}}",
                    )
                    root["securitySchemes"][name] shouldBe nodeOf("{type: http, scheme: basic}")
                }
            }
        }
    }

    context("a name that starts with x- among paths, operations and responses") {
        test("stays an extension") {
            val item = "{get: {parameters: [{name: a, in: query, type: string}]}}"
            val response = "{description: ok, schema: {type: file}}"
            val root = upgraded(
                "paths:",
                "  x-$PATH: $item",
                "  $PATH: {x-get: {schema: 1}, get: {responses: {x-ok: $response}}}",
            ).root["paths"]

            root["x-$PATH"] shouldBe nodeOf(item)
            root[PATH] shouldBe nodeOf("{x-get: {schema: 1}, get: {responses: {x-ok: $response}}}")
        }
    }
})
