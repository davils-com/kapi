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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.catalog.CatalogNaming
import com.davils.kapi.mcp.core.catalog.CatalogSnapshot
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kapi.mcp.core.tool.toolHints
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.JsonObject

private const val TOOL: String =
    """{"name":"add","title":"Add","description":"Adds a note","inputSchema":{"type":"object","oneOf":[{}]},""" +
        """"outputSchema":{"type":"object"},"annotations":{"readOnlyHint":false,"destructiveHint":false,""" +
        """"idempotentHint":true,"openWorldHint":false},""" +
        """"icons":[{"src":"https://example.com/a.png","sizes":["48x48"],"theme":"dark"}],"_meta":{"a":1}}"""

private const val RESOURCE: String =
    """{"uri":"notes://all","name":"all","title":"All","description":"Every note","mimeType":"text/plain","size":7,""" +
        """"annotations":{"audience":["user"],"priority":0.5,"lastModified":"2026-01-01T00:00:00Z"}}"""

private const val TEMPLATE: String =
    """{"uriTemplate":"notes://{id}","name":"one","title":"One","description":"A note","mimeType":"text/plain"}"""

private const val PROMPT: String =
    """{"name":"sum","title":"Sum","description":"Sums up","arguments":[""" +
        """{"name":"length","title":"Length","description":"How long","required":true},{"name":"tone","required":false}]}"""

private val completer: Completer = Completer { Completion.NONE }

private fun toolOf(text: String): Outcome<Tool, String> =
    DefinitionReader.tool(objectOf(text)) { ToolResult.text("done") }

private fun resourceOf(text: String): Outcome<Resource, String> =
    DefinitionReader.resource(objectOf(text)) { ResourceMissing }

private fun templateOf(text: String, completes: Completer? = null): Outcome<ResourceTemplate, String> =
    DefinitionReader.template(objectOf(text), completes) { ResourceMissing }

private fun promptOf(text: String, completes: Completer? = null): Outcome<Prompt, String> =
    DefinitionReader.prompt(objectOf(text), completes) { PromptResult(emptyList()) }

private fun snapshotOf(declare: ContributionBuilder.() -> Unit): CatalogSnapshot {
    val catalog = catalog(SchemaCompiler { Outcome.Success(SchemaCheck { emptyList() }) }) {
        naming = CatalogNaming.PLAIN
    }
    val contribution = contribution("notes") {
        hasTrustedHints = true
        declare()
    }
    catalog.add(contribution) shouldBe Outcome.Success(Unit)
    return catalog.snapshot
}

private fun <T> Outcome<T, String>.reason(): String = shouldBeInstanceOf<Outcome.Failure<String>>().failure

class DefinitionReaderTest : FunSpec({
    context("a definition is the same after the way over the wire") {
        test("a tool") {
            val tool = toolOf(TOOL).value()

            DefinitionJson.tool(snapshotOf { tool(tool) }.tools.single()) shouldBe objectOf(TOOL)
            tool.definition.hints shouldBe toolHints {
                isDestructive = false
                isIdempotent = true
                isOpenWorld = false
            }
        }

        test("a resource") {
            val resource = resourceOf(RESOURCE).value()

            DefinitionJson.resource(snapshotOf { resource(resource) }.resources.single()) shouldBe objectOf(RESOURCE)
        }

        test("a template") {
            val template = templateOf(TEMPLATE, completer).value()

            DefinitionJson.template(snapshotOf { template(template) }.templates.single()) shouldBe objectOf(TEMPLATE)
            templateOf(TEMPLATE).value().definition.name shouldBe "one"
        }

        test("a prompt") {
            val prompt = promptOf(PROMPT, completer).value()

            DefinitionJson.prompt(snapshotOf { prompt(prompt) }.prompts.single()) shouldBe objectOf(PROMPT)
            promptOf("""{"name":"bare"}""").value().definition.arguments shouldBe emptyList()
        }
    }

    context("a definition that breaks a rule") {
        test("is refused with the member") {
            val table = mapOf(
                toolOf("""{"inputSchema":{"type":"object"}}""") to "name",
                toolOf("""{"name":"a"}""") to "inputSchema",
                toolOf("""{"name":"a","inputSchema":[]}""") to "inputSchema",
                toolOf("""{"name":"a","inputSchema":{"type":"object"},"outputSchema":true}""") to "outputSchema",
                resourceOf("""{"uri":"notes://all"}""") to "name",
                templateOf("""{"name":"one"}""") to "uriTemplate",
                promptOf("""{"name":"sum","arguments":[1]}""") to "arguments",
                promptOf("""{"name":"sum","arguments":[{}]}""") to "name",
            )
            table.forEach { [read, member] -> read.reason() shouldContain member }
        }

        test("is refused by the rules of the catalog") {
            toolOf("""{"name":"a b","inputSchema":{"type":"object"}}""").reason() shouldNotContain "a b"
            toolOf("""{"name":"a","inputSchema":{"type":"string"}}""").shouldBeInstanceOf<Outcome.Failure<String>>()
        }
    }

    context("a member nobody needs") {
        test("is left out with the wrong type") {
            val tool = toolOf(
                """{"name":"a","inputSchema":{"type":"object"},"title":1,"description":[],""" +
                    """"annotations":7,"icons":3,"_meta":0}""",
            ).value().definition

            tool.title shouldBe null
            tool.description shouldBe null
            tool.hints shouldBe toolHints {}
            tool.icons shouldBe emptyList<Icon>()
            tool.metadata shouldBe JsonObject(emptyMap())
        }

        test("does not make a tool reading and destructive at once") {
            val hints = toolOf(
                """{"name":"a","inputSchema":{"type":"object"},""" +
                    """"annotations":{"readOnlyHint":true,"destructiveHint":true}}""",
            ).value().definition.hints

            hints.isReadOnly shouldBe true
            hints.isDestructive shouldBe toolHints { isReadOnly = true }.isDestructive
        }

        test("loses only what is wrong in it") {
            val icons = toolOf(
                """{"name":"a","inputSchema":{"type":"object"},"icons":[{"src":"http://example.com/a.png"},1,{},""" +
                    """{"src":"https://example.com/b.png","mimeType":"image/png","theme":"blue"}]}""",
            ).value().definition.icons
            icons shouldBe listOf(Icon(uri = "https://example.com/b.png", mediaType = "image/png"))

            val annotations = resourceOf(
                """{"uri":"notes://all","name":"all","size":-1,"annotations":{"audience":["user","nobody",1],""" +
                    """"priority":7,"lastModified":"yesterday"}}""",
            ).value().definition.annotations
            annotations.audience.size shouldBe 1
            annotations.priority shouldBe null
            annotations.lastModified shouldBe null
        }

        test("is left out where it is no word, number or list") {
            val nonsense = listOf(
                """{"audience":"user","priority":[]}""",
                """{"priority":-1}""",
                """{"priority":"high"}""",
            )
            nonsense.forEach { text ->
                val read = resourceOf("""{"uri":"notes://all","name":"all","size":{},"annotations":$text}""").value()

                read.definition.annotations shouldBe Annotations.EMPTY
                read.definition.size shouldBe null
            }
            val prompt = promptOf("""{"name":"sum","arguments":[{"name":"a","required":"true"}]}""").value()
            prompt.definition.arguments
                .single()
                .isRequired shouldBe false
        }
    }
})
