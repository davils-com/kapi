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

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.fixture.MARKED
import com.davils.kapi.codegen.core.fixture.answering
import com.davils.kapi.codegen.core.fixture.offered
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.toolCodesOf
import com.davils.kapi.codegen.core.fixture.toolRefusalsOf
import com.davils.kapi.codegen.core.fixture.toolsOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val OBJECT: String = "{schema: {type: object, properties: {name: {type: string}}}}"

private const val TEXT: String = "{schema: {type: string}}"

private const val SUCCESS: String = "'200'"

private const val OUTPUT: String = "output("

private const val JSON: String = "application/json"

private const val NAMED: String = "$JSON: $OBJECT"

private val described: List<String> = offered(MARKED, answering(NAMED))

private fun answers(vararg responses: String): List<String> =
    offered(MARKED, "responses: {${responses.joinToString()}}")

private fun content(status: String, content: String): String = "$status: {description: ok, content: {$content}}"

private val success: String = content(status = SUCCESS, content = NAMED)

private suspend fun refusalsOf(content: String): List<String> = toolRefusalsOf(offered(MARKED, answering(content)))

class ToolAnswersTest : FunSpec({
    context("the result of a tool") {
        test("is the object of the answer") {
            val tools = toolsOf(described)

            tools shouldContain OUTPUT
            tools shouldNotContain "isWrapped"
        }

        test("holds any other answer as its result") {
            val tools = toolsOf(offered(MARKED, answering("$JSON: $TEXT")))

            tools shouldContain "isWrapped = true"
            tools shouldContain """{\"result\":{\"type\":\"string\"}},\"required\":[\"result\"]"""
        }

        test("holds one of several answers as its result") {
            val tools = toolsOf(answers(success, content(status = "'201'", content = "$JSON: $TEXT")))

            tools shouldContain """{\"result\":{\"anyOf\":["""
        }

        test("is the same object for the same answer of several statuses") {
            val tools = toolsOf(answers(success, content(status = "'201'", content = NAMED)))

            tools shouldNotContain "isWrapped"
            tools shouldNotContain "anyOf"
        }

        test("is not described when an answer may also have no JSON") {
            val empty = "'204': {description: ok}"
            val tools = toolsOf(answers(success, empty))

            tools shouldNotContain OUTPUT
            tools shouldContain "accept("
        }

        test("is the default answer when no status is a success") {
            val tools = toolsOf(
                answers(
                    content(
                        status = "default",
                        content = NAMED,
                    ),
                    content(status = "'404'", content = "text/plain: $TEXT"),
                ),
            )

            tools shouldContain OUTPUT
            tools shouldContain """accept(MediaRange.of("text/plain"))"""
        }

        test("accepts the failures it can read and none that it cannot") {
            val tools = toolsOf(
                answers(
                    "'204': {description: ok}",
                    content(status = "'400'", content = "application/problem+json: $OBJECT"),
                    content(status = "'404'", content = "text/html: $TEXT"),
                    content(status = "'409'", content = "'text/*': $TEXT"),
                    content(status = "'500'", content = "application/xml: $OBJECT"),
                    content(status = "'503'", content = "text/event-stream: $TEXT"),
                ),
            )

            val accepted = tools.lines().filter { line -> "accept(" in line }

            accepted.map(String::trim) shouldBe listOf(
                """accept(MediaRange.of("application/problem+json"))""",
                """accept(MediaRange.of("text/html"))""",
            )
        }
    }

    context("the content of an answer") {
        test("is JSON before text") {
            val tools = toolsOf(offered(MARKED, answering("text/plain: $TEXT, $JSON: $OBJECT")))

            tools shouldContain """accept(MediaRange.of("application/json"))"""
            tools shouldNotContain "text/plain"
        }

        test("is JSON for a range that holds it") {
            toolsOf(offered(MARKED, answering("'*/*': $OBJECT"))) shouldContain
                """accept(MediaRange.of("application/json"))"""
        }

        test("is text as it comes") {
            val tools = toolsOf(offered(MARKED, answering("text/csv: $TEXT")))

            tools shouldContain """accept(MediaRange.of("text/csv"))"""
            tools shouldNotContain OUTPUT
        }

        test("names the media type of a resource") {
            val mark = "x-kapi-mcp: {as: resource, uri: 'pets://all'}"

            toolsOf(offered(mark, answering("text/csv: $TEXT"))) shouldContain """mediaType = "text/csv""""
        }

        listOf("image/png", "application/xml", "text/xml", "'text/*'").forEach { type ->
            test("is not $type") {
                refusalsOf("$type: $TEXT") shouldBe listOf("its answer is neither JSON nor text")
            }
        }

        listOf(
            "text/event-stream: $TEXT",
            "application/x-ndjson: $TEXT",
            "$JSON: {itemSchema: {type: string}}",
            "$JSON: {x-kapi-stream: records, schema: {type: string}}",
        ).forEach { content ->
            test("is no stream such as $content") {
                refusalsOf(content) shouldBe listOf("its answer is a stream")
            }
        }
    }

    context("a value a model should not see") {
        val secret = schemas(
            listOf(
                "Pet: {type: object, properties: {owner: {\$ref: '#/components/schemas/Owner'}}}",
                "Owner: {type: object, properties: {parent: {\$ref: '#/components/schemas/Pet'}, key: SECRET}}",
            ),
        )
        val lines = offered(MARKED, answering("$JSON: {schema: {\$ref: '#/components/schemas/Pet'}}"))

        test("draws a warning however deep it lies") {
            val marked = secret.map { line ->
                line.replace(
                    oldValue = "SECRET",
                    newValue = "{type: string, x-kapi-sensitive: true}",
                )
            }

            toolCodesOf(lines + marked) shouldBe listOf(CodegenCodes.TOOL_SENSITIVE)
        }

        test("draws none when no schema of the answer has one") {
            val plain = secret.map { line -> line.replace(oldValue = "SECRET", newValue = "{type: string}") }

            toolCodesOf(lines + plain) shouldBe emptyList()
        }
    }

    context("a schema that cannot stand alone") {
        test("refuses the tool") {
            val dynamic = "$JSON: {schema: {\$dynamicRef: '#node', \$dynamicAnchor: node}}"

            toolCodesOf(offered(MARKED, answering(dynamic))) shouldBe
                listOf(CodegenCodes.TOOL_UNSUPPORTED)
        }
    }

    context("the security of a tool") {
        test("is that of the operation, and what no client can send refuses it") {
            val lines = offered(MARKED, "security: [{gone: []}]", answering(NAMED))
            val keys = listOf("components:", "  securitySchemes: {gone: {type: http, scheme: digest}}")

            toolCodesOf(lines + keys) shouldBe listOf(CodegenCodes.TOOL_UNSUPPORTED)
        }
    }
})
