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
import com.davils.kapi.mcp.core.catalog.CatalogRefusal
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.Root
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.principal.principal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

private const val SECRET: String = "s3cret"
private const val URI: String = "file:///a"

private val question: InputRequest = InputRequest.Form(key = "who", message = SECRET, schema = objectSchema())

private val makers: List<() -> Any> = listOf(
    { Content.Text(SECRET) },
    { Content.Image(SECRET.encodeToByteString(), "image/png") },
    { Content.Audio(SECRET.encodeToByteString(), "audio/wav") },
    { Content.Link(uri = URI, name = "a", title = "A", description = SECRET, mediaType = "text/plain", size = 1) },
    { Content.Embedded(ResourceContents.Text(uri = URI, text = SECRET)) },
    { ResourceContents.Text(uri = URI, text = SECRET) },
    { ResourceContents.Binary(URI, SECRET.encodeToByteString()) },
    { Annotations(setOf(Audience.User), priority = 0.5, lastModified = Instant.fromEpochSeconds(1)) },
    { ToolResult.text(SECRET) },
    { ToolResult.failure(SECRET) },
    { ToolResult.structured(arguments("a" to SECRET)) },
    { ResourceResult(ResourceContents.Text(uri = URI, text = SECRET)) },
    { PromptMessage.user(SECRET) },
    { PromptMessage.assistant(SECRET) },
    { PromptResult(listOf(PromptMessage.user(SECRET)), "a prompt") },
    { InputRequest.Form(key = "name", message = SECRET, schema = objectSchema()) },
    { InputRequest.Link(key = "login", message = SECRET, url = "https://example.com") },
    { InputRequest.Sampling(key = "model", messages = listOf(PromptMessage.user(SECRET)), maxTokens = 1) },
    { InputRequest.Roots("folders") },
    { InputAnswer.Accepted(arguments("a" to SECRET)) },
    { InputAnswer.Sampled(listOf(Content.Text(SECRET)), model = "m") },
    { InputAnswer.Roots(listOf(Root("file:///$SECRET"))) },
    { LogEntry(level = LogLevel.Info, text = SECRET, logger = "a") },
    { LogEntry(LogLevel.Info, SECRET) },
    { InputRequired(listOf(question), JsonPrimitive(SECRET)) },
    { Completion(listOf(SECRET), total = 3, hasMore = true) },
    { Caller(principal = principal("ada"), clientName = "client", clientVersion = "1") },
    { ArgumentProblem(pointer = "/a", message = "is required") },
    { CallOutcome.Answered(ToolResult.text(SECRET)) },
    { invalid("" to "is wrong") },
    { CallOutcome.Refused(Refusal.NotApproved, "no") },
    { CallOutcome.Unavailable(Unavailability.Draining) },
    { CallOutcome.Failed("IOException") },
    { ApprovalDecision.Approved("ada") },
    { ApprovalDecision.Rejected("no") },
    { CatalogRefusal.NamespaceTaken("files") },
    { CatalogRefusal.NameTaken(listOf("files_read")) },
    { CatalogRefusal.NameTooLong(listOf("files_read"), maximum = 3) },
    { CatalogRefusal.SchemaRefused(tool = "read", reason = "it is broken") },
    { CatalogRefusal.Full("maxTools") },
    { CompletionTarget.Prompt("review") },
    { CompletionTarget.Template("file:///{path}") },
)

class ValuesTest : FunSpec({
    test("values compare by what they hold and never show content") {
        makers.forEach { make ->
            val value = make()

            value shouldBe make()
            value.hashCode() shouldBe make().hashCode()
            value shouldNotBe SECRET
            value.toString() shouldNotContain SECRET
            makers.count { other -> other() == value } shouldBe 1
        }
    }

    test("a reply asks at least one question and none twice") {
        val question = InputRequest.Form(key = "name", message = "Who?", schema = objectSchema())
        val tooMany = List(ContributionLimits.MAX_QUESTIONS + 1) { index ->
            InputRequest.Form(key = "$index", message = "Who?", schema = objectSchema())
        }
        val tooLarge = JsonArray(List(ContributionLimits.MAX_NODES) { JsonPrimitive(0) })

        shouldThrow<IllegalArgumentException> { InputRequired(emptyList()) }
        shouldThrow<IllegalArgumentException> { InputRequired(listOf(question, question)) }
        shouldThrow<IllegalArgumentException> { InputRequired(tooMany) }
        shouldThrow<IllegalArgumentException> { InputRequired(listOf(question), tooLarge) }
        InputRequired(tooMany.drop(1)).requests.size shouldBe ContributionLimits.MAX_QUESTIONS
    }

    test("a completion holds at most as many values as the protocol allows") {
        val all = List(ContributionLimits.MAX_SUGGESTIONS + 1) { index -> "$index" }

        shouldThrow<IllegalArgumentException> { Completion(all) }
        val first = Completion.of(all)
        first.values.size shouldBe ContributionLimits.MAX_SUGGESTIONS
        first.total shouldBe all.size
        first.hasMore shouldBe true
        Completion.of(all.drop(1)).hasMore shouldBe false
    }

    test("a priority lies between 0 and 1") {
        shouldThrow<IllegalArgumentException> { Annotations(priority = 1.1) }
        shouldThrow<IllegalArgumentException> { Annotations(priority = -0.1) }
        Annotations(priority = 1.0).priority shouldBe 1.0
    }
})
