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
import com.davils.kapi.codegen.core.fixture.messages
import com.davils.kapi.codegen.core.fixture.offered
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.toolCodesOf
import com.davils.kapi.codegen.core.fixture.toolGenerationOf
import com.davils.kapi.codegen.core.fixture.toolRefusalsOf
import com.davils.kapi.codegen.core.fixture.toolsOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val PET: String = "/pets/{petId}"

private const val ID: String = "{name: petId, in: path, required: true, schema: {type: string}}"

private const val NOTE: String = "{name: note, in: query, schema: {type: string}}"

private const val DAY: String = "{name: day, in: query, required: true, schema: {type: string}}"

private const val PARAMETERS: String = "parameters: [$ID, $NOTE, $DAY]"

private const val LONG_TITLE: Int = 257

private const val LONG_DESCRIPTION: Int = 16_385

private suspend fun refusalOf(mark: String, method: String = "get", vararg fields: String): List<String> {
    val lines = offered("x-kapi-mcp: {$mark}", PARAMETERS, OK, *fields, method = method, path = PET)
    toolCodesOf(lines).toSet() shouldBe setOf(CodegenCodes.TOOL_UNSUPPORTED)
    return toolRefusalsOf(lines)
}

class ToolRulesTest : FunSpec({
    context("the arguments a model does not see") {
        test("are left out of the schema, and a fixed one is sent") {
            val mark = "x-kapi-mcp: {fixed: {day: monday, note: [a, {b: 1}]}}"
            val tools = toolsOf(offered(mark, PARAMETERS, OK, path = PET))

            tools shouldContain """fixed("day", "\"monday\"")"""
            tools shouldContain """fixed("note", "[\"a\",{\"b\":1}]")"""
            tools shouldContain """{\"petId\":{\"type\":\"string\"}},\"required\":[\"petId\"]"""
        }

        test("may be optional ones, which are never sent") {
            val tools = toolsOf(offered("x-kapi-mcp: {hidden: [note]}", PARAMETERS, OK, path = PET))

            tools shouldNotContain "note"
        }

        test("are no required ones without a fixed value") {
            refusalOf("hidden: [day]") shouldBe listOf(
                "x-kapi-mcp hides the argument \"day\", which is required and has no fixed value",
            )
            val fixed = offered("x-kapi-mcp: {hidden: [day], fixed: {day: x}}", PARAMETERS, OK, path = PET)
            toolCodesOf(fixed).shouldBeEmpty()
        }

        test("are arguments of the operation") {
            refusalOf("hidden: [week], fixed: {year: 1}") shouldBe listOf(
                "x-kapi-mcp names the argument \"week\", which it does not take",
                "x-kapi-mcp names the argument \"year\", which it does not take",
            )
        }
    }

    context("the hints") {
        test("never call a tool both reading and destructive") {
            refusalOf("hints: {readOnly: true, destructive: true}", method = "post") shouldBe
                listOf("its hints say both readOnly and destructive")
        }

        listOf("put", "patch", "delete").forEach { method ->
            test("never call a $method reading") {
                refusalOf("hints: {readOnly: true}", method = method) shouldBe
                    listOf("its hints say readOnly, but ${method.uppercase()} is no read")
            }
        }

        test("may call a post reading, such as a search") {
            val search = offered("x-kapi-mcp: {hints: {readOnly: true}}", PARAMETERS, OK, method = "post", path = PET)

            toolsOf(search) shouldContain "isReadOnly = true"
        }
    }

    context("a resource") {
        test("names its required arguments in its uri and takes only those") {
            val mark = "x-kapi-mcp: {as: resource, uri: 'pets://{petId}{?day}'}"
            val tools = toolsOf(offered(mark, PARAMETERS, OK, path = PET))

            tools shouldContain """uri = "pets://{petId}{?day}""""
            tools shouldContain """argument("day","""
            tools shouldNotContain "note"
            tools shouldNotContain "input("
        }

        test("may have a fixed value instead of a variable, and no variable at all") {
            val mark = "x-kapi-mcp: {as: resource, uri: 'pets://all', fixed: {petId: all, day: today}}"

            toolsOf(offered(mark, PARAMETERS, OK, path = PET)) shouldContain """fixed("petId", "\"all\"")"""
        }

        test("has a uri, which a tool has not") {
            refusalOf("as: resource").first() shouldBe "a resource needs a uri, and only a resource has one"
            refusalOf("uri: 'pets://{petId}'") shouldBe listOf("a resource needs a uri, and only a resource has one")
        }

        test("is read") {
            refusalOf("as: resource, uri: 'pets://{petId}{?day}'", method = "post") shouldBe
                listOf("a resource is read with GET, not with POST")
        }

        test("names no other arguments and forgets no required one") {
            refusalOf("as: resource, uri: 'pets://{petId}{?week}'") shouldBe listOf(
                "its uri does not name the required argument \"day\"",
                "its uri names \"week\", which is no argument",
            )
        }
    }

    context("the texts") {
        test("are not longer than a catalog takes") {
            refusalOf("title: ${"a".repeat(LONG_TITLE)}, description: ${"b".repeat(LONG_DESCRIPTION)}") shouldBe listOf(
                "its description is longer than 16384 characters; give a shorter one in x-kapi-mcp",
                "its title is longer than 256 characters",
            )
        }
    }

    context("an operation") {
        test("that switches the protocol is no tool") {
            refusalOf("fixed: {}", fields = arrayOf("x-kapi-upgrade: tunnel")) shouldBe
                listOf("it switches the protocol")
        }

        test("has a name of its own as a tool") {
            val same = paths(
                "/a: {get: {operationId: readA, description: Reads, x-kapi-mcp: pet, $OK}}",
                "/b: {get: {operationId: readB, description: Reads, x-kapi-mcp: pet, $OK}}",
            )

            toolCodesOf(same).toSet() shouldBe setOf(CodegenCodes.NAME_COLLISION)
        }

        test("has a name of its own as a function") {
            val same = paths(
                "/a: {get: {operationId: read-a, description: Reads, x-kapi-mcp: one, $OK}}",
                "/b: {get: {operationId: readA, description: Reads, x-kapi-mcp: two, $OK}}",
            )

            toolCodesOf(same).toSet() shouldBe setOf(CodegenCodes.NAME_COLLISION)
        }
    }

    context("the arguments") {
        test("have names of their own, which x-kapi-name gives") {
            val twice = "{name: petId, in: query, schema: {type: string}}"
            val named = "{name: petId, x-kapi-name: owner, in: query, schema: {type: string}}"

            toolRefusalsOf(offered(MARKED, "parameters: [$ID, $twice]", OK, path = PET)) shouldBe
                listOf("two of its arguments are called \"petId\"; name a parameter with x-kapi-name")
            toolsOf(offered(MARKED, "parameters: [$ID, $named]", OK, path = PET)) shouldContain
                """argument("owner", ArgumentPlace.Query, ParameterFormat("petId","""
        }

        test("draw a warning when some models refuse their names") {
            val odd = "parameters: [{name: 'filter[day]', in: query, schema: {type: string}}]"
            val generation = toolGenerationOf(offered(MARKED, odd, OK))

            generation.codes() shouldBe listOf(CodegenCodes.TOOL_ARGUMENT)
            generation.messages().single() shouldContain "x-kapi-name"
        }
    }
})
