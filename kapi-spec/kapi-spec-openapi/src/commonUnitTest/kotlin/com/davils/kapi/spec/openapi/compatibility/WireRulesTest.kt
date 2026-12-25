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

package com.davils.kapi.spec.openapi.compatibility

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val HEADER_ADDED: String = "response-header-added"

private const val SERIALIZATION: String = "parameter-serialization"

private const val EMPTY_VALUE: String = "parameter-empty-value"

private const val VARIABLE_CHANGED: String = "server-variable-changed"

private const val ANY_TOTAL: String = "X-Total: {}"

private const val SERVER_REMOVED: String = "server-removed"

private const val SERVER_ADDED: String = "server-added"

private fun header(text: String): String = """
    |paths:
    |  /pets:
    |    get:
    |      responses:
    |        '200':
    |          description: OK
    |          headers: {$text}
""".trimMargin()

private fun parameter(text: String): String = """
    |paths:
    |  /pets:
    |    get:
    |      parameters:
    |        - {name: q, in: query, schema: {type: string}$text}
    |      responses: {'200': {description: OK}}
""".trimMargin()

private fun server(variable: String): String = """
    |servers:
    |  - url: https://{stage}.example.com
    |    variables: {stage: {default: live$variable}}
    |paths: {}
""".trimMargin()

private fun placed(top: String = "", path: String = "", operation: String = ""): String {
    val lines = listOf(
        "servers: [$top]",
        "paths:",
        "  /pets:",
        "    servers: [$path]",
        "    get:",
        "      servers: [$operation]",
        "      responses: {'200': {description: OK}}",
    )
    return lines.joinToString("\n")
}

class WireRulesTest : FunSpec({
    context("the headers of a response") {
        test("report that they are required or optional") {
            val optional = header("X-Total: {schema: {type: integer}}")
            val required = header("X-Total: {required: true, schema: {type: integer}}")

            (required to optional).outcome() shouldBe listOf("response-header-optional" to clientsBreak)
            (optional to required).outcome() shouldBe listOf("response-header-required" to providersBreak)
        }

        test("report that they come, change their form or are deprecated") {
            val plain = header("X-Total: {schema: {type: integer}}")
            val exploded = header("X-Total: {explode: true, schema: {type: integer}}")
            val styled = header("X-Total: {style: simple, explode: false, schema: {type: integer}}")
            val deprecated = header("X-Total: {deprecated: true, schema: {type: integer}}")

            (header("") to plain).outcome() shouldBe listOf(HEADER_ADDED to noneBreaks)
            (header("") to header("X-Total: {required: true, schema: {}}")).outcome() shouldBe
                listOf(HEADER_ADDED to providersBreak)
            (plain to exploded).outcome() shouldBe listOf("response-header-serialization" to bothBreak)
            (plain to styled).rules().shouldBeEmpty()
            (plain to deprecated).rules() shouldBe listOf("response-header-deprecated")
            (deprecated to deprecated).rules().shouldBeEmpty()
        }

        test("report one that leads nowhere as added and as not compared") {
            val missing = header($$"X-Total: {$ref: '#/components/headers/Missing'}")

            (header("") to missing).outcome() shouldBe listOf("incomplete" to bothBreak, HEADER_ADDED to noneBreaks)
        }

        test("stay required without a change") {
            val required = header("X-Total: {required: true, schema: {type: integer}}")

            (required to required).rules().shouldBeEmpty()
            (header(ANY_TOTAL) to header(ANY_TOTAL)).rules().shouldBeEmpty()
        }

        test("report a content that replaces the schema") {
            val content = header("X-Total: {content: {text/plain: {}}}")

            (content to content).rules().shouldBeEmpty()
            (header(ANY_TOTAL) to content).rules() shouldBe listOf("response-header-serialization")
        }
    }

    context("the parameters of a request") {
        test("are equal when they write their defaults") {
            (parameter("") to parameter(", style: form, explode: true, allowReserved: false")).rules().shouldBeEmpty()
        }

        test("report reserved characters and empty values") {
            (parameter("") to parameter(", allowReserved: true")).outcome() shouldBe listOf(SERIALIZATION to bothBreak)
            (parameter("") to parameter(", allowEmptyValue: true")).outcome() shouldBe
                listOf(EMPTY_VALUE to providersBreak)
            (parameter(", allowEmptyValue: true") to parameter("")).outcome() shouldBe
                listOf(EMPTY_VALUE to clientsBreak)
        }

        test("break both sides when a required one is removed") {
            val without = header("").replace(oldValue = "          headers: {}", newValue = "")

            (parameter(", required: true") to without).outcome() shouldBe listOf("parameter-removed" to bothBreak)
        }
    }

    context("a parameter without schema and content") {
        test("is carried as its style says") {
            val bare = parameter("").replace(oldValue = ", schema: {type: string}", newValue = "")

            (bare to bare).rules().shouldBeEmpty()
            val styled = bare.replace(oldValue = "in: query", newValue = "in: query, style: pipeDelimited")
            (bare to styled).rules() shouldBe listOf(SERIALIZATION)
        }
    }

    context("the parameters of a path") {
        test("are matched by their name when the path has no place for them") {
            val placeless = "{name: ghost, in: path, required: true"
            val ghost = parameter("").replace(oldValue = "{name: q, in: query", newValue = placeless)

            (ghost to ghost).rules().shouldBeEmpty()
            (ghost to ghost.replace(oldValue = "type: string", newValue = "type: integer")).rules() shouldBe
                listOf("type-changed")
        }
    }

    context("servers") {
        test("are the root of the document when it names none") {
            val other = "{url: https://b.example.com}"

            (placed() to placed(operation = other)).rules() shouldBe listOf(SERVER_REMOVED, SERVER_ADDED)
            (placed() to placed(operation = "{url: /}")).rules().shouldBeEmpty()
            (placed(path = "{url: /}") to placed()).rules().shouldBeEmpty()
        }

        test("may name a variable the baseline does not declare") {
            val plain = server("")
            val ported = plain.replace(oldValue = "{default: live}", newValue = "{default: live}, port: {default: '1'}")

            (ported to plain).rules().shouldBeEmpty()
            (plain to ported).rules().shouldBeEmpty()
        }

        test("report the values their variables allow") {
            val free = server("")
            val both = server(", enum: [live, test]")
            val live = server(", enum: [live]")

            (both to live).outcome() shouldBe listOf(VARIABLE_CHANGED to clientsBreak)
            (free to live).outcome() shouldBe listOf(VARIABLE_CHANGED to clientsBreak)
            (live to both).outcome() shouldBe listOf(VARIABLE_CHANGED to noneBreaks)
            (live to free).outcome() shouldBe listOf(VARIABLE_CHANGED to noneBreaks)
        }

        test("of a path or an operation replace those of the document") {
            val top = "{url: https://a.example.com}"
            val other = "{url: https://b.example.com}"

            (placed(top = top) to placed(top = top, operation = other)).rules() shouldBe
                listOf(SERVER_REMOVED, SERVER_ADDED)
            (placed(top = top, path = other) to placed(top = top)).rules() shouldBe
                listOf(SERVER_REMOVED, SERVER_ADDED)
            (placed(top = top, path = other) to placed(top = top, operation = other)).rules().shouldBeEmpty()
        }
    }
})
