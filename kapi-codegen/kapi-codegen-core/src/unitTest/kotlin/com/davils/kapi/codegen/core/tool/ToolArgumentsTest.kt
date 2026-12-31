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
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.offered
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.toolCodesOf
import com.davils.kapi.codegen.core.fixture.toolGenerationOf
import com.davils.kapi.codegen.core.fixture.toolRefusalsOf
import com.davils.kapi.codegen.core.fixture.toolsOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val FLAT: String = "{type: object, properties: {a: {type: string}, b: {type: integer}}}"

private const val FORM: String = "application/x-www-form-urlencoded"

private fun taking(vararg parameters: String): List<String> =
    offered(MARKED, "parameters: [${parameters.joinToString()}]", OK)

private suspend fun refusalOf(parameter: String): String = toolRefusalsOf(taking(parameter)).single()

private fun nested(levels: Int): String = List(levels) { "{type: array, items: " }.joinToString("") +
    "{}" +
    "}".repeat(levels)

private fun sending(schema: String): List<String> = offered(
    MARKED,
    "requestBody: {description: What to keep, content: {application/json: {schema: $schema}}}",
    OK,
    method = "post",
)

private const val VALUES: Int = 20_000

private const val LEVELS: Int = 60

class ToolArgumentsTest : FunSpec({
    context("a parameter") {
        test("is sent the way the document says") {
            val tools = toolsOf(
                taking(
                    "{name: a, in: query, style: deepObject, explode: true, schema: $FLAT}",
                    "{name: b, in: query, style: pipeDelimited, explode: false, schema: {type: array, items: {}}}",
                    "{name: c, in: query, allowReserved: true, schema: {type: string}}",
                    "{name: d, in: cookie, schema: {type: string}}",
                    "{name: E, in: header, explode: true, schema: $FLAT}",
                ),
            )

            tools shouldContain """ArgumentPlace.Query, ParameterFormat("a", ParameterStyle.DeepObject, true))"""
            tools shouldContain """ArgumentPlace.Query, ParameterFormat("b", ParameterStyle.PipeDelimited, false))"""
            tools shouldContain """ParameterFormat("c", ParameterStyle.Form, true, isReservedAllowed = true))"""
            tools shouldContain """ArgumentPlace.Cookie, ParameterFormat("d", ParameterStyle.Form, true))"""
            tools shouldContain """ArgumentPlace.Header, ParameterFormat("E", ParameterStyle.Simple, true))"""
        }

        test("is described to a model, unless its schema says more") {
            val tools = toolsOf(
                taking(
                    "{name: a, in: query, description: The first, schema: {type: string}}",
                    "{name: b, in: query, description: The second, schema: {type: string, description: Better}}",
                    "{name: c, in: query, description: The third, schema: {}}",
                    "{name: d, in: query, description: ' ', schema: {type: string}}",
                ),
            )

            tools shouldContain """\"description\":\"The first\""""
            tools shouldNotContain "The second"
            tools shouldContain """\"c\":{\"description\":\"The third\"}"""
            tools shouldContain """\"d\":{\"type\":\"string\"}"""
        }

        test("of the path item counts unless the operation has its own") {
            val item = "parameters: [{name: a, in: query, schema: {type: string}}], "
            val own = "parameters: [{name: a, in: query, schema: {type: integer}}]"
            val lines = offered(MARKED, own, OK).map { line ->
                line.replace(
                    oldValue = "{get:",
                    newValue = "{${item}get:",
                )
            }

            toolsOf(lines) shouldContain """{\"a\":{\"type\":\"integer\"}}"""
        }

        listOf("Accept", "content-type", "AUTHORIZATION").forEach { name ->
            test("called $name is a header kapi sets itself, with a warning") {
                val generation = toolGenerationOf(taking("{name: $name, in: header, schema: {type: string}}"))

                generation.codes() shouldBe listOf(CodegenCodes.PARAMETER_RESERVED_HEADER)
            }
        }

        test("holds no object inside an object or a list") {
            val message = "the parameter \"a\" is no text, list or flat object"

            refusalOf("{name: a, in: query, schema: {type: array, items: $FLAT}}") shouldBe message
            refusalOf("{name: a, in: query, schema: {type: object, properties: {b: $FLAT}}}") shouldBe message
            refusalOf("{name: a, in: query, schema: {type: object, additionalProperties: $FLAT}}") shouldBe message
        }

        test("has a name a cookie can have") {
            refusalOf("{name: 'a b', in: cookie, schema: {type: string}}") shouldBe
                "the parameter \"a b\" is no text, list or flat object"
        }

        test("with a content is no text a tool can write") {
            refusalOf("{name: a, in: query, content: {application/json: {schema: {type: string}}}}") shouldBe
                "the parameter \"a\" is no text, list or flat object"
        }

        test("may take anything or nothing") {
            val tools = toolsOf(
                taking(
                    "{name: a, in: query, description: Anything, schema: true}",
                    "{name: b, in: query, description: Nothing, schema: false}",
                ),
            )

            tools shouldContain """\"a\":{\"description\":\"Anything\"}"""
            tools shouldContain """\"b\":{\"not\":{},\"description\":\"Nothing\"}"""
        }

        test("may refer to its schema, which may refer to the same one twice") {
            val pets = schemas(
                listOf(
                    "Tag: {allOf: [{\$ref: '#/components/schemas/Name'}, {\$ref: '#/components/schemas/Name'}]}",
                    "Name: {type: string}",
                ),
            )
            val tools = toolsOf(taking("{name: a, in: query, schema: {\$ref: '#/components/schemas/Tag'}}") + pets)

            tools shouldContain """listOf("Name", "Tag")"""
        }
    }

    context("the whole query") {
        test("is JSON or the fields of a form") {
            val json = toolsOf(taking("{name: q, in: querystring, content: {application/json: {schema: $FLAT}}}"))
            val form = toolsOf(taking("{name: q, in: querystring, content: {$FORM: {schema: $FLAT}}}"))

            json shouldContain """argument("q", ArgumentPlace.QueryText, """
            form shouldContain """argument("q", ArgumentPlace.Query, ParameterFormat("q", ParameterStyle.Form, true))"""
        }

        listOf(
            "{text/plain: {schema: {type: string}}}",
            "{'*/*': {schema: $FLAT}}",
            "{$FORM: {}}",
            "{$FORM: {schema: {type: string}}}",
            "{$FORM: {schema: {type: object, properties: {a: $FLAT}}}}",
        ).forEach { content ->
            test("is not $content") {
                refusalOf("{name: q, in: querystring, content: $content}") shouldBe
                    "the parameter \"q\" is no text, list or flat object"
            }
        }
    }

    context("the size of the arguments") {
        test("is bounded, for a catalog refuses a larger schema") {
            val many = List(VALUES) { index -> index }.joinToString()

            refusalOf("{name: a, in: query, schema: {type: integer, enum: [$many]}}") shouldBe
                "the schema of its arguments is too large"
        }

        test("is bounded in depth as well") {
            toolCodesOf(sending(nested(LEVELS))).shouldBeEmpty()
            toolRefusalsOf(sending(nested(LEVELS + 1))) shouldBe listOf("the schema of its arguments is too large")
        }

        test("counts what the arguments refer to") {
            val many = List(VALUES) { index -> index }.joinToString()
            val large = schemas(listOf("Many: {type: integer, enum: [$many]}"))
            val lines = taking("{name: a, in: query, schema: {\$ref: '#/components/schemas/Many'}}") + large

            toolCodesOf(lines) shouldBe listOf(CodegenCodes.TOOL_UNSUPPORTED)
        }
    }

    context("an operation without arguments") {
        test("takes an empty object") {
            toolCodesOf(offered(MARKED, OK)).shouldBeEmpty()
            toolsOf(offered(MARKED, OK)) shouldContain
                """"{\"type\":\"object\",\"additionalProperties\":false}""""
        }
    }
})
