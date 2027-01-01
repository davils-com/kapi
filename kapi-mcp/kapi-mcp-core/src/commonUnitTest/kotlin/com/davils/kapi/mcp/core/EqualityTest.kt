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

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.catalog.CatalogNaming
import com.davils.kapi.mcp.core.catalog.CatalogRefusal
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.Root
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.toolHints
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val SITE: String = "https://example.com"

private val values: Map<String, (String) -> List<Any>> = mapOf(
    "content" to { mark ->
        val bytes = mark.encodeToByteString()
        listOf(
            Content.Text(mark),
            Content.Image(bytes, mark),
            Content.Audio(bytes, mark),
            Content.Link(uri = mark, name = mark),
            Content.Embedded(ResourceContents.Text(uri = mark, text = mark)),
            ResourceContents.Text(uri = mark, text = mark),
            ResourceContents.Binary(mark, bytes),
            Annotations(priority = mark.length.toDouble() / 10),
            Icon("$SITE/$mark"),
        )
    },
    "replies" to { mark ->
        val text = ResourceContents.Text(uri = mark, text = mark)
        listOf(
            ToolResult.text(mark),
            ResourceResult(text),
            PromptResult(listOf(PromptMessage(Audience.User, Content.Text(mark)))),
            PromptMessage(Audience.User, Content.Text(mark)),
            InputRequired(listOf(InputRequest.Link(key = mark, message = mark, url = SITE))),
            InputRequest.Link(key = mark, message = mark, url = SITE),
            InputRequest.Form(key = mark, message = mark, schema = JsonObject(emptyMap())),
            InputRequest.Sampling(key = mark, messages = listOf(PromptMessage.user(mark)), maxTokens = 1),
            InputRequest.Roots(mark),
            InputAnswer.Accepted(JsonObject(mapOf(mark to JsonPrimitive(mark)))),
            InputAnswer.Sampled(listOf(Content.Text(mark)), model = mark),
            InputAnswer.Roots(listOf(Root("file:///$mark"))),
            Root(uri = "file:///$mark", name = mark),
            LogEntry(level = LogLevel.Info, text = mark, logger = mark),
            Completion(listOf(mark)),
        )
    },
    "outcomes" to { mark ->
        listOf(
            CallOutcome.Answered(mark),
            CallOutcome.Failed(mark),
            CallOutcome.Invalid(listOf(ArgumentProblem(pointer = mark, message = mark))),
            CallOutcome.Refused(Refusal.NotApproved, mark),
            CallOutcome.Unavailable(Unavailability.entries[mark.length]),
            ArgumentProblem(pointer = mark, message = mark),
            ApprovalDecision.Approved(mark),
            ApprovalDecision.Rejected(mark),
            Caller(clientName = mark),
        )
    },
    "refusals of a catalog" to { mark ->
        listOf(
            CatalogRefusal.NamespaceTaken(mark),
            CatalogRefusal.NameTaken(listOf(mark)),
            CatalogRefusal.NameTooLong(listOf(mark), 1),
            CatalogRefusal.SchemaRefused(tool = mark, reason = mark),
            CatalogRefusal.Full(mark),
        )
    },
    "queries and settings" to { mark ->
        listOf(
            CompletionTarget.Prompt(mark),
            CompletionTarget.Template(mark),
            RemoteEndpoint.Http("$SITE/$mark"),
            RemoteEndpoint.Process(executable = "/usr/bin/$mark"),
            toolHints { isReadOnly = mark.length == 1 },
        )
    },
    "definitions" to { mark ->
        val contribution = everything(mark)
        val snapshot = catalogOf(contribution).snapshot
        val prompt = contribution.prompts.single().definition
        listOf(
            contribution.tools.single().definition,
            contribution.resources.single().definition,
            contribution.templates.single().definition,
            prompt,
            prompt.arguments.single(),
            contribution.servers.single(),
            snapshot,
            snapshot.tools.single(),
        )
    },
)

class EqualityTest : FunSpec({
    values.forEach { [group, build] ->
        test("$group compare by their content alone") {
            val [first, second] = List(2) { build("a") }
            val other = build("bb")

            first.forEachIndexed { index, value ->
                withClue("$value") {
                    value shouldBe second[index]
                    value.hashCode() shouldBe second[index].hashCode()
                    value.toString() shouldBe second[index].toString()
                    value shouldNotBe other[index]
                    value.equals(group) shouldBe false
                }
            }
        }
    }

    test("values with several parts differ in each of them") {
        val problem = ArgumentProblem(pointer = "a", message = "a")
        val completion = Completion(listOf("a"), total = 2, hasMore = true)
        val tooLong = CatalogRefusal.NameTooLong(listOf("a"), 1)
        val refused = CatalogRefusal.SchemaRefused(tool = "a", reason = "a")
        val rejection = CallOutcome.Refused(Refusal.NotApproved)

        problem shouldNotBe ArgumentProblem(pointer = "a", message = "b")
        completion shouldNotBe Completion(listOf("a"), total = 1, hasMore = true)
        completion shouldNotBe Completion(listOf("a"), total = 2, hasMore = false)
        tooLong shouldNotBe CatalogRefusal.NameTooLong(listOf("a"), 2)
        refused shouldNotBe CatalogRefusal.SchemaRefused(tool = "a", reason = "b")
        rejection shouldNotBe CallOutcome.Refused(Refusal.Forbidden)
        "$rejection $completion" shouldBe "Refused(NotApproved, none) Completion(1 values, total=2, hasMore=true)"
    }

    test("what is not set is shown as none") {
        "${Annotations.EMPTY}" shouldBe "Annotations(audience=[], priority=none, lastModified=none)"
        "${Icon("$SITE/a")}" shouldBe """Icon("$SITE/a", mediaType=none)"""
        "${Icon("$SITE/a", mediaType = "image/png")}" shouldBe
            """Icon("$SITE/a", mediaType=image/png)"""
        "${CatalogNaming.PLAIN}" shouldBe "CatalogNaming(separator=none)"
        "${ApprovalDecision.Approved()} ${ApprovalDecision.Rejected()}" shouldBe "Approved(by=none) Rejected(none)"
    }
})

private fun everything(mark: String): Contribution = contribution("all") {
    tool("tool") {
        description = mark
        handle { ToolResult.text(mark) }
    }
    resource(uri = "file:///a", name = "resource") {
        description = mark
        read { ResourceResult(emptyList()) }
    }
    template(uriTemplate = "file:///{path}", name = "template") {
        description = mark
        read { ResourceResult(emptyList()) }
    }
    prompt("prompt") {
        argument("argument") { description = mark }
        render { PromptResult(emptyList()) }
    }
    server("server") {
        description = mark
        endpoint = RemoteEndpoint.Http(SITE)
    }
}
