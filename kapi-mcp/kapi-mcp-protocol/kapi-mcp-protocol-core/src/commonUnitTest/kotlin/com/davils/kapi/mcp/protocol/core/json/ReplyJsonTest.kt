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

import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.Json
import kotlin.time.Instant

private const val PNG: String = "image/png"

private const val SIZE: Long = 3

class ReplyJsonTest : FunSpec({
    context("content") {
        test("is written by its kind") {
            val bytes = "abc".encodeToByteString()
            val contents = mapOf(
                Content.Text("a") to """{"type":"text","text":"a"}""",
                Content.Image(bytes, PNG) to """{"type":"image","data":"YWJj","mimeType":"$PNG"}""",
                Content.Audio(bytes, "audio/wav") to """{"type":"audio","data":"YWJj","mimeType":"audio/wav"}""",
                Content.Link(uri = "a:b", name = "b") to """{"type":"resource_link","uri":"a:b","name":"b"}""",
                Content.Embedded(ResourceContents.Text(uri = "a:b", text = "t")) to
                    """{"type":"resource","resource":{"uri":"a:b","text":"t"}}""",
                Content.Embedded(ResourceContents.Binary("a:b", bytes)) to
                    """{"type":"resource","resource":{"uri":"a:b","blob":"YWJj"}}""",
            )
            contents.forEach { [content, expected] -> ContentJson.write(content) shouldBe objectOf(expected) }
        }

        test("says for whom it is") {
            val annotations = Annotations(
                audience = setOf(Audience.User, Audience.Assistant),
                priority = 0.5,
                lastModified = Instant.parse("2026-01-02T03:04:05Z"),
            )
            val content = Content.Text(text = "a", annotations = annotations, metadata = objectOf("""{"m":1}"""))
            ContentJson.write(content) shouldBe objectOf(
                """{"type":"text","text":"a","annotations":{"audience":["user","assistant"],"priority":0.5,""" +
                    """"lastModified":"2026-01-02T03:04:05Z"},"_meta":{"m":1}}""",
            )
        }

        test("a link tells what it leads to") {
            val link = Content.Link(
                uri = "a:b",
                name = "b",
                title = "B",
                description = "It.",
                mediaType = PNG,
                size = SIZE,
            )
            ContentJson.write(link) shouldBe objectOf(
                """{"type":"resource_link","uri":"a:b","name":"b","title":"B","description":"It.",""" +
                    """"mimeType":"$PNG","size":3}""",
            )
        }
    }

    context("a result") {
        test("of a tool spells out its structure when it says nothing else") {
            val value = objectOf("""{"a":1}""")
            ReplyJson.tool(ToolResult(content = emptyList(), structured = value)) shouldBe objectOf(
                """{"content":[{"type":"text","text":"{\"a\":1}"}],"structuredContent":{"a":1},"isError":false}""",
            )
            ReplyJson.tool(ToolResult(content = listOf(Content.Text("x")), structured = value)) shouldBe objectOf(
                """{"content":[{"type":"text","text":"x"}],"structuredContent":{"a":1},"isError":false}""",
            )
            ReplyJson.tool(ToolResult(content = emptyList(), isError = true, metadata = value)) shouldBe
                objectOf("""{"content":[],"isError":true,"_meta":{"a":1}}""")
        }

        test("of a resource, a prompt and a completion") {
            val contents = ResourceContents.Text(uri = "a:b", text = "t", mediaType = "text/plain")
            ReplyJson.resource(ResourceResult(listOf(contents))) shouldBe
                objectOf("""{"contents":[{"uri":"a:b","mimeType":"text/plain","text":"t"}]}""")
            val message = PromptMessage(Audience.Assistant, Content.Text("t"))
            ReplyJson.prompt(PromptResult(listOf(message), "It.")) shouldBe objectOf(
                """{"description":"It.","messages":[{"role":"assistant","content":{"type":"text","text":"t"}}]}""",
            )
            ReplyJson.completion(Completion(values = listOf("a"), total = 2, hasMore = true)) shouldBe
                objectOf("""{"completion":{"values":["a"],"total":2,"hasMore":true}}""")
            ReplyJson.completion(Completion(emptyList())) shouldBe
                objectOf("""{"completion":{"values":[],"hasMore":false}}""")
        }
    }

    context("a question") {
        test("is a form or a link") {
            val form = InputRequest.Form(key = "k", message = "What?", schema = objectOf("""{"type":"object"}"""))
            InputJson.write(form) shouldBe
                objectOf("""{"mode":"form","message":"What?","requestedSchema":{"type":"object"}}""")
            val link = InputRequest.Link(key = "k", message = "There.", url = "https://a.example")
            InputJson.write(link) shouldBe objectOf("""{"mode":"url","message":"There.","url":"https://a.example"}""")
        }

        test("is answered, declined or left alone") {
            val read = { text: String -> InputJson.answerOrNull(Json.parseToJsonElement(text)) }
            read("""{"action":"accept","content":{"a":1}}""") shouldBe InputAnswer.Accepted(objectOf("""{"a":1}"""))
            read("""{"action":"accept"}""") shouldBe InputAnswer.Accepted()
            read("""{"action":"decline"}""") shouldBe InputAnswer.Declined
            read("""{"action":"cancel"}""") shouldBe InputAnswer.Cancelled
            listOf("1", "{}", """{"action":1}""", """{"action":"other"}""", """{"action":"accept","content":1}""")
                .forEach { text -> read(text) shouldBe null }
        }
    }
})
