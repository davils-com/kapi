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

package com.davils.kapi.mcp.operation

import com.davils.kapi.mcp.operation.fixture.CREATE_PET
import com.davils.kapi.mcp.operation.fixture.GET_PET
import com.davils.kapi.mcp.operation.fixture.LIST_PETS
import com.davils.kapi.mcp.operation.fixture.PET_FILE
import com.davils.kapi.mcp.operation.fixture.Pets
import com.davils.kapi.mcp.operation.fixture.objectOf
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val CLOCK: String = "Clock"

private const val NOW: String = "now"

private const val NOW_PATH: String = "/now"

private const val ANY_OBJECT: String = """{"type":"object"}"""

private const val TWICE: String = "twice"

class OperationToolsTest : FunSpec({
    test("the tools are found by their names") {
        val tool = Pets.tools[GET_PET].shouldNotBeNull()

        tool.operation shouldBe GET_PET
        tool.title shouldBe "Find a pet"
        tool.description shouldBe "Returns one pet."
        tool.hints.isReadOnly shouldBe true
        tool.isApprovalRequired shouldBe false
        tool.uri.shouldBeNull()
        tool.mediaType.shouldBeNull()
        Pets.tools["missing"].shouldBeNull()
        Pets.tools[CREATE_PET].shouldNotBeNull().isApprovalRequired shouldBe true
        Pets.tools[PET_FILE].shouldNotBeNull().uri shouldBe "pets://{petId}"
    }

    test("a schema stands alone, with the definitions of what is sent or answered") {
        val created = Pets.tools[CREATE_PET].shouldNotBeNull()
        val found = Pets.tools[GET_PET].shouldNotBeNull()

        created.input shouldBe objectOf(
            $$"""{"type":"object","properties":{"body":{"$ref":"#/$defs/Pet"}},"$defs":{"Pet":{"type":"object",""" +
                """"required":["name"],"properties":{"name":{"type":"string"}}}}}""",
        )
        found.output shouldBe objectOf(
            $$"""{"type":"object","$ref":"#/$defs/Pet","$defs":{"Pet":{"type":"object","required":["id"],""" +
                """"properties":{"id":{"type":"integer"}}}}}""",
        )
        created.output.shouldBeNull()
    }

    test("a schema that was not set takes no argument") {
        val tools = operationTools(
            name = CLOCK,
            version = "1",
        ) { tool(name = NOW, path = NOW_PATH, request = apiCall(operation = NOW, method = "GET")) { } }

        tools.all.single().input shouldBe objectOf("""{"type":"object","additionalProperties":false}""")
    }

    test("two tools never share a name") {
        shouldThrow<IllegalArgumentException> {
            operationTools(name = CLOCK, version = "1") {
                repeat(2) {
                    tool(
                        name = TWICE,
                        path = NOW_PATH,
                        request = apiCall(operation = TWICE, method = "GET"),
                    ) { }
                }
            }
        }
    }

    test("the arguments in the path are the ones it names, no more and no less") {
        val format = ParameterFormat("id", ParameterStyle.Simple, false)

        shouldThrow<IllegalArgumentException> {
            operationTools(
                name = CLOCK,
                version = "1",
            ) { tool(name = TWICE, path = "/{id}", request = apiCall(operation = TWICE, method = "GET")) { } }
        }
        shouldThrow<IllegalArgumentException> {
            operationTools(name = CLOCK, version = "1") {
                tool(
                    name = TWICE,
                    path = NOW_PATH,
                    request = apiCall(operation = TWICE, method = "GET"),
                ) { argument("id", ArgumentPlace.Path, format) }
            }
        }
    }

    test("the definitions may hold only what is sent") {
        val tools = operationTools(name = CLOCK, version = "1") {
            definitions { listOf("""{"input":{"At":{"type":"string"}}}""") }
            tool(name = NOW, path = NOW_PATH, request = apiCall(operation = NOW, method = "GET")) {
                input(parts = listOf(ANY_OBJECT), definitions = listOf("At"))
                output(listOf(ANY_OBJECT))
            }
        }
        val tool = tools.all.single()

        tool.input shouldBe objectOf($$"""{"type":"object","$defs":{"At":{"type":"string"}}}""")
        tool.output shouldBe objectOf(ANY_OBJECT)
    }

    test("the texts say what they are") {
        Pets.tools.toString() shouldBe "OperationTools(Petstore, 1.4.0, 7 tools)"
        Pets.tools[LIST_PETS].shouldNotBeNull().toString() shouldBe
            "OperationTool(listPets, ToolHints(isReadOnly=false, " +
            "isDestructive=true, isIdempotent=false, isOpenWorld=true))"
    }
})
