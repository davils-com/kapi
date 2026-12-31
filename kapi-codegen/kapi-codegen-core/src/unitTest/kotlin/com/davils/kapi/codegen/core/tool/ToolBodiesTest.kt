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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.fixture.MARKED
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.offered
import com.davils.kapi.codegen.core.fixture.toolRefusalsOf
import com.davils.kapi.codegen.core.fixture.toolsOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val FORM: String = "application/x-www-form-urlencoded"

private const val TEXT: String = "{schema: {type: string}}"

private fun sending(content: String, vararg fields: String): List<String> =
    offered(MARKED, "requestBody: {required: true, content: {$content}}", OK, *fields, method = "post")

private fun form(properties: String, encoding: String = ""): List<String> =
    sending("$FORM: {schema: {type: object, properties: {$properties}}$encoding}")

class ToolBodiesTest : FunSpec({
    context("a JSON body") {
        test("is sent with the media type of the document, before a form") {
            toolsOf(sending("$FORM: $TEXT, application/vnd.pet+json: $TEXT")) shouldContain
                """jsonBody("body", MediaType.parse("application/vnd.pet+json"))"""
        }

        test("is plain JSON for a range") {
            toolsOf(sending("application/*+json: $TEXT")) shouldContain
                """jsonBody("body", MediaType.parse("application/json"))"""
        }

        test("without a schema takes anything") {
            toolsOf(sending("application/json: {}")) shouldContain """{\"body\":{}}"""
        }

        test("of an operation with x-kapi-tri-state requires nothing") {
            val pet = "{schema: {type: object, required: [name], properties: {name: {type: string}}}}"

            toolsOf(sending("application/json: $pet")) shouldContain """\"required\":[\"name\"]"""
            toolsOf(sending("application/json: $pet", "x-kapi-tri-state: true")) shouldNotContain
                """\"required\":[\"name\"]"""
        }
    }

    context("a form") {
        test("sends its lists as texts and the rest that is nested as JSON") {
            val fields = "a: {type: string}, b: {type: array, items: {type: string}}, c: {type: object}, " +
                "d: {type: array, items: {type: object}}, e: {type: array}, f: {enum: [x, y]}, g: {enum: [1]}"

            toolsOf(form(fields)) shouldContain """formBody("body", listOf("c", "d", "e", "g"))"""
        }

        test("is an object") {
            toolRefusalsOf(sending("$FORM: $TEXT")) shouldBe listOf("its form is no object")
        }

        test("holds no file") {
            toolRefusalsOf(form("a: {type: string, format: binary}")) shouldBe
                listOf("the field \"a\" of its form is a file")
        }

        listOf(
            "style: spaceDelimited",
            "explode: false",
            "allowReserved: true",
            "headers: {X-A: {schema: {type: string}}}",
        ).forEach { encoding ->
            test("has no field with $encoding") {
                toolRefusalsOf(
                    form(
                        properties = "a: {type: string}",
                        encoding = ", encoding: {a: {$encoding}}",
                    ),
                ) shouldBe
                    listOf("the field \"a\" of its form has an encoding of its own")
            }
        }

        test("may say the media type of a field") {
            toolsOf(
                form(
                    properties = "a: {type: object}",
                    encoding = ", encoding: {a: {contentType: application/json}}",
                ),
            ) shouldContain
                """formBody("body", listOf("a"))"""
        }
    }

    context("any other body") {
        listOf("multipart/form-data", "application/xml", "text/plain", "application/octet-stream").forEach { type ->
            test("such as $type is refused") {
                toolRefusalsOf(sending("$type: $TEXT")) shouldBe listOf("its request body is neither JSON nor a form")
            }
        }
    }
})
