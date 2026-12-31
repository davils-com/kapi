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

package com.davils.kapi.mcp.core

import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.content.IconTheme
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.prompt.prompt
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.resource.resource
import com.davils.kapi.mcp.core.resource.resourceTemplate
import com.davils.kapi.mcp.core.tool.tool
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val NAMESPACE: String = "files"
private const val TOOL: String = "read"
private const val README: String = "file:///README.md"
private const val README_NAME: String = "readme"
private const val FILE: String = "file:///{path}"
private const val REVIEW: String = "review"
private const val GITHUB: String = "github"
private const val ICON: String = "https://a.example"
private const val KINDS: Int = 5
private const val TEXT: String = "text"
private const val MARKDOWN: String = "text/markdown"
private const val VAULT_ENTRY: String = "vault/github"

class ContributionTest : FunSpec({
    test("holds what was declared") {
        val icon = Icon(
            uri = "https://example.com/icon.png",
            mediaType = "image/png",
            sizes = listOf("48x48"),
            theme = IconTheme.Dark,
        )
        val shared = tool("shared") { handle { ToolResult.text(TEXT) } }
        val contribution = contribution(NAMESPACE) {
            instructions = "Read before you write."
            tool(TOOL) {
                title = "Read"
                description = "Reads a file."
                input = objectSchema("path")
                output = objectSchema(TEXT)
                metadata = arguments("vendor" to "davils")
                icon(icon)
                hints {
                    isReadOnly = true
                    isOpenWorld = false
                }
                handle { ToolResult.text(TEXT) }
            }
            tool(shared)
            resource(uri = README, name = README_NAME) {
                title = "Read me"
                description = "The start."
                mediaType = MARKDOWN
                size = 12
                annotations = Annotations(setOf(Audience.User), priority = 1.0)
                metadata = arguments("a" to "b")
                updates = flowOf(Unit)
                icon(icon)
                read { ResourceResult(emptyList()) }
            }
            template(uriTemplate = "file:///{+path}", name = "file") {
                title = "A file"
                description = "Any file."
                mediaType = TEXT
                annotations = Annotations.EMPTY
                metadata = arguments("a" to "b")
                icon(icon)
                read { ResourceResult(emptyList()) }
                complete(Completer { Completion.NONE })
            }
            prompt(REVIEW) {
                title = "Review"
                description = "Reviews code."
                metadata = arguments("a" to "b")
                icon(icon)
                argument("code") {
                    title = "Code"
                    description = "What to review."
                    isRequired = true
                }
                argument("style")
                render { PromptResult(listOf(PromptMessage.user("Review it."))) }
            }
            server(GITHUB) {
                title = "GitHub"
                description = "Issues."
                endpoint = RemoteEndpoint.Http(
                    url = "https://mcp.example.com/mcp",
                    secretHeaders = mapOf("Authorization" to VAULT_ENTRY),
                )
            }
        }

        contribution.toString() shouldBe
            "Contribution(files, tools=2, resources=1, templates=1, prompts=1, servers=1)"
        val read = contribution.tools.first().definition
        read.title shouldBe "Read"
        read.output shouldBe objectSchema(TEXT)
        read.icons shouldContainExactly listOf(icon)
        read.hints.isDestructive shouldBe false
        read.hints.isIdempotent shouldBe true
        val template = contribution.templates.single()
        template.definition.variables shouldContainExactly listOf("path")
        val prompt = contribution.prompts.single()
        prompt.definition.arguments.map { argument -> argument.name to argument.isRequired } shouldContainExactly
            listOf("code" to true, "style" to false)
        val texts = listOf(contribution.tools, contribution.resources, contribution.templates, contribution.prompts)
        texts.map { entries -> entries.first().toString() } shouldContainExactly listOf(
            "Tool(read)",
            """Resource(ResourceDefinition("file:///README.md"))""",
            """ResourceTemplate(TemplateDefinition("file:///{+path}"))""",
            "Prompt(review)",
        )
    }

    test("takes what was declared on its own") {
        val list = resource(uri = "notes://all", name = "all") { read { ResourceMissing } }
        val note = resourceTemplate(uriTemplate = "notes://{id}", name = "one") { read { ResourceMissing } }
        val summary = prompt("sum") { render { PromptResult(emptyList()) } }
        val elsewhere = remoteServer(GITHUB) { endpoint = RemoteEndpoint.Http("https://mcp.example.com/mcp") }

        val notes = contribution("notes") {
            resource(list)
            template(note)
            prompt(summary)
            server(elsewhere)
        }

        notes.servers shouldBe listOf(elsewhere)
        notes.resources shouldBe listOf(list)
        notes.templates shouldBe listOf(note)
        notes.prompts shouldBe listOf(summary)
        shouldThrow<ValidationException> { resource(uri = "notes://all", name = "all") {} }
        shouldThrow<ValidationException> { remoteServer(GITHUB) {} }
    }

    test("a tool that says nothing about itself counts as destructive") {
        val hints = tool(TOOL) { handle { ToolResult.text(TEXT) } }.definition.hints

        listOf(hints.isReadOnly, hints.isDestructive, hints.isIdempotent, hints.isOpenWorld) shouldContainExactly
            listOf(false, true, false, true)
    }

    test("refuses names the protocol does not allow") {
        val tooLong = "x".repeat(ContributionLimits.MAX_NAME_LENGTH + 1)
        val refused = listOf("", "a b", "ä", "a/b", "a:b", "a[b", "a`b", "a~b", tooLong)

        refused.forEach { name ->
            codesOf { tool(name) { handle { ToolResult.text(TEXT) } } } shouldContainExactly
                listOf(ContributionViolationCodes.INVALID_NAME)
        }
        val longest = "x".repeat(ContributionLimits.MAX_NAME_LENGTH)
        tool(longest) { handle { ToolResult.text(TEXT) } }.definition.name shouldBe longest
    }

    test("refuses a namespace that is no kebab name") {
        listOf("", "Files", "a_b", "a--b", "a-", "1a", "x".repeat(ContributionLimits.MAX_NAMESPACE_LENGTH + 1))
            .forEach { namespace ->
                codesOf { contribution(namespace) { } } shouldContainExactly
                    listOf(ContributionViolationCodes.INVALID_NAME)
            }
    }

    test("refuses a name that is declared twice") {
        val codes = codesOf {
            contribution(NAMESPACE) {
                repeat(2) {
                    tool(TOOL) { handle { ToolResult.text(TEXT) } }
                    resource(uri = README, name = README_NAME) { read { ResourceResult(emptyList()) } }
                    template(uriTemplate = FILE, name = "file") { read { ResourceResult(emptyList()) } }
                    prompt(REVIEW) { render { PromptResult(emptyList()) } }
                    server(GITHUB) { endpoint = RemoteEndpoint.Process("/usr/bin/server") }
                }
            }
        }

        codes shouldContainExactly List(KINDS) { ViolationCode.DUPLICATE }
    }

    test("refuses what nothing serves") {
        val codes = codesOf {
            contribution(NAMESPACE) {
                tool(TOOL) { }
                resource(uri = README, name = README_NAME) { }
                template(uriTemplate = FILE, name = "file") { }
                prompt(REVIEW) { }
                server(GITHUB) { }
            }
        }

        codes shouldContainExactly List(KINDS) { ContributionViolationCodes.MISSING_HANDLER }
    }

    test("refuses schemas that describe no object or are too large") {
        val deep = (0..ContributionLimits.MAX_DEPTH).fold<Int, JsonElement>(JsonPrimitive(1)) { inner, _ ->
            JsonObject(mapOf("a" to inner))
        }
        val wide = JsonArray(List(ContributionLimits.MAX_NODES) { JsonPrimitive(0) })
        val type = "type" to JsonPrimitive("object")
        val refused = listOf(
            JsonObject(emptyMap()),
            JsonObject(mapOf("type" to JsonPrimitive("array"))),
            JsonObject(mapOf(type, "properties" to deep)),
            JsonObject(mapOf(type, "enum" to wide)),
        )

        refused.forEach { schema ->
            val codes = codesOf {
                tool(TOOL) {
                    input = schema
                    handle { ToolResult.text(TEXT) }
                }
            }
            codes shouldContainExactly listOf(ContributionViolationCodes.INVALID_SCHEMA)
        }
    }

    test("refuses texts, icons and metadata past their limits") {
        val icon = Icon("data:image/png;base64,AA==")
        val codes = codesOf {
            tool(TOOL) {
                title = "x".repeat(ContributionLimits.MAX_TITLE_LENGTH + 1)
                description = " "
                metadata = JsonObject(mapOf("a" to JsonArray(List(ContributionLimits.MAX_NODES) { JsonPrimitive(0) })))
                repeat(ContributionLimits.MAX_ICONS + 1) { icon(icon) }
                handle { ToolResult.text(TEXT) }
            }
        }

        codes shouldContainExactly
            listOf(ViolationCode.TOO_LONG, ViolationCode.REQUIRED, ViolationCode.TOO_MANY, ViolationCode.TOO_LONG)
    }

    test("refuses a read-only tool that destroys") {
        val codes = codesOf {
            tool(TOOL) {
                hints {
                    isReadOnly = true
                    isDestructive = true
                    isIdempotent = true
                }
                handle { ToolResult.text(TEXT) }
            }
        }

        codes shouldContainExactly listOf(ContributionViolationCodes.CONTRADICTION)
    }

    test("refuses URIs, sizes and templates that cannot be read") {
        val codes = codesOf {
            contribution(NAMESPACE) {
                resource(uri = "file:///a b", name = "spaced") {
                    size = -1
                    read { ResourceResult(emptyList()) }
                }
                template(uriTemplate = "file:///{a}{b}", name = "adjacent") { read { ResourceResult(emptyList()) } }
            }
        }

        codes shouldContainExactly listOf(
            ContributionViolationCodes.INVALID_URI,
            ViolationCode.OUT_OF_RANGE,
            ContributionViolationCodes.INVALID_URI,
        )
    }

    test("refuses URIs that are empty, too long or hold control characters") {
        val refused = listOf("", "a:" + "x".repeat(ContributionLimits.MAX_URI_LENGTH), "a:\u007F", "a:\n")

        refused.forEach { uri ->
            codesOf {
                contribution(NAMESPACE) { resource(uri = uri, name = "a") { read { ResourceResult(emptyList()) } } }
            } shouldContainExactly listOf(ContributionViolationCodes.INVALID_URI)
        }
    }

    test("refuses too many arguments of a prompt") {
        val codes = codesOf {
            contribution(NAMESPACE) {
                prompt(REVIEW) {
                    repeat(ContributionLimits.MAX_PARAMETERS + 1) { index -> argument("argument-$index") }
                    render { PromptResult(emptyList()) }
                }
            }
        }

        codes shouldContain ViolationCode.TOO_MANY
    }

    test("compares definitions by what a client sees") {
        fun definition(text: String) = tool(TOOL) {
            description = text
            handle { ToolResult.text(TEXT) }
        }.definition

        definition("a") shouldBe definition("a")
        definition("a").hashCode() shouldBe definition("a").hashCode()
        definition("a") shouldNotBe definition("b")
        definition("a").hints shouldBe definition("b").hints
        definition("a").toString() shouldBe "ToolDefinition(read, ToolHints(isReadOnly=false, isDestructive=true, " +
            "isIdempotent=false, isOpenWorld=true))"
    }

    test("an endpoint never shows its variables or header fields") {
        val process = RemoteEndpoint.Process(
            executable = "/usr/bin/server",
            arguments = listOf("--stdio"),
            variables = mapOf("LANG" to "C"),
            secretVariables = mapOf("TOKEN" to VAULT_ENTRY),
            workingDirectory = "/srv",
        )
        val http = RemoteEndpoint.Http(
            url = "https://example.com/mcp",
            headers = mapOf("X-Team" to "a"),
            secretHeaders = mapOf("X-Key" to VAULT_ENTRY),
        )

        process.toString() shouldBe """Process("/usr/bin/server", 1 arguments)"""
        http.toString() shouldNotContain VAULT_ENTRY
        process shouldBe RemoteEndpoint.Process(
            executable = process.executable,
            arguments = process.arguments,
            variables = process.variables,
            secretVariables = process.secretVariables,
            workingDirectory = process.workingDirectory,
        )
        http shouldBe RemoteEndpoint.Http(url = http.url, headers = http.headers, secretHeaders = http.secretHeaders)
        setOf(process.hashCode(), http.hashCode()).size shouldBe 2
        process shouldNotBe http
    }

    test("an icon needs a safe address") {
        listOf("http://example.com/a.png", "javascript:alert(1)", "https://a b").forEach { uri ->
            shouldThrow<IllegalArgumentException> { Icon(uri) }
        }
        Icon(ICON) shouldBe Icon(ICON)
        Icon(ICON).toString() shouldBe """Icon("https://a.example", mediaType=none)"""
    }
})

private fun codesOf(block: () -> Unit): List<ViolationCode> {
    val refusal = shouldThrow<ValidationException>(block)
    return refusal.report.violations.map { violation -> violation.code }
}
