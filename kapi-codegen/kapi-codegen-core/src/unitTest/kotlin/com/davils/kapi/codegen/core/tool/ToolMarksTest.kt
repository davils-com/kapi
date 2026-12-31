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
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.offered
import com.davils.kapi.codegen.core.fixture.toolGenerationOf
import com.davils.kapi.codegen.core.fixture.toolsOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private val invalid: List<String> = listOf(
    "null",
    "1",
    "[true]",
    "''",
    "a name",
    "{name: 'a/b'}",
    "{name: true}",
    "{title: ' '}",
    "{description: 3}",
    "{as: prompt}",
    "{uri: ''}",
    "{hints: {}}",
    "{hints: {harmless: true}}",
    "{hints: {readOnly: 'yes'}}",
    "{hints: true}",
    "{approval: 'yes'}",
    "{fixed: [a]}",
    "{hidden: []}",
    "{hidden: [1]}",
    "{hidden: note}",
    "{retries: 3}",
)

class ToolMarksTest : FunSpec({
    context("the keyword of a tool") {
        invalid.forEach { value ->
            test("refuses $value") {
                toolGenerationOf(offered("x-kapi-mcp: $value", OK)).codes() shouldBe
                    listOf(CodegenCodes.EXTENSION_VALUE)
            }
        }

        test("names the tool with a text") {
            toolsOf(offered("x-kapi-mcp: read_a.pet-1", OK)) shouldContain """tool("read_a.pet-1", "/pets", request)"""
        }

        test("sets the texts, the hints and the approval of the tool with a mapping") {
            val mark = "{name: pet, title: One pet, description: Shows it, approval: true, hints: {openWorld: false}}"
            val tools = toolsOf(offered("x-kapi-mcp: $mark", OK))

            tools shouldContain """tool("pet", "/pets", request) {"""
            tools shouldContain """title = "One pet""""
            tools shouldContain """description = "Shows it""""
            tools shouldContain "isApprovalRequired = true"
            tools shouldContain "isReadOnly = true\n                isOpenWorld = false"
        }

        test("may say what is already so") {
            val tools = toolsOf(offered("x-kapi-mcp: {as: tool, approval: false, fixed: {}}", OK))

            tools shouldContain """tool("readPet", "/pets", request) {"""
            tools shouldNotContain "isApprovalRequired"
        }
    }

    context("the texts of a tool") {
        test("are the summary as the title and the description, or the summary for both") {
            val described = toolsOf(offered("summary: One pet", "x-kapi-mcp: true", OK))
            val summary = "  '/pets': {get: {operationId: readPet, summary: One pet, x-kapi-mcp: true, $OK}}"
            val summarised = toolsOf(listOf("paths:", summary))

            described shouldContain """title = "One pet""""
            described shouldContain """description = "Reads a pet""""
            summarised shouldContain """description = "One pet""""
        }

        test("leave out a title that is too long for one") {
            val long = "a".repeat(ToolTexts.MOST_TITLE + 1)

            toolsOf(offered("summary: $long", "x-kapi-mcp: true", OK)) shouldNotContain "title ="
        }
    }
})
