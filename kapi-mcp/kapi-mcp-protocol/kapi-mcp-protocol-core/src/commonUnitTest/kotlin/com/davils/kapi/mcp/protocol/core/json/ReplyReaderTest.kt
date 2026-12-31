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
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonObject

private const val URI: String = "notes://1"

private const val CONTENT: String = "content"

private const val MOST: Int = 100

private const val PNG: String = "image/png"

private val some: JsonObject = objectOf("""{"a":1}""")

private fun <T> Outcome<T, String>.reason(): String = shouldBeInstanceOf<Outcome.Failure<String>>().failure

class ReplyReaderTest : FunSpec({
    context("an answer is the same after the way over the wire") {
        test("the result of a tool") {
            val bytes = "bytes".encodeToByteString()
            val result = ToolResult(
                content = listOf(
                    Content.Text("text", Annotations(audience = setOf(Audience.Assistant), priority = 0.1), some),
                    Content.Image(bytes, PNG),
                    Content.Audio(bytes, "audio/wav"),
                    Content.Link(uri = URI, name = "one", title = "One", mediaType = "text/plain", size = 3),
                    Content.Embedded(ResourceContents.Text(uri = URI, text = "a note", metadata = some)),
                    Content.Embedded(ResourceContents.Binary(URI, bytes, PNG)),
                ),
                structured = some,
                isError = true,
                metadata = some,
            )

            ReplyReader.tool(ReplyJson.tool(result)).value() shouldBe result
        }

        test("the contents of a resource") {
            val result = ResourceResult(ResourceContents.Text(uri = URI, text = "a note", mediaType = "text/plain"))

            ReplyReader.resource(ReplyJson.resource(result)).value() shouldBe result
        }

        test("a prompt") {
            val result = PromptResult(listOf(PromptMessage.user("a"), PromptMessage.assistant("b")), "Two messages")

            ReplyReader.prompt(ReplyJson.prompt(result)).value() shouldBe result
        }

        test("suggestions") {
            val completion = Completion(values = listOf("a", "b"), total = 7, hasMore = true)

            ReplyReader.completion(ReplyJson.completion(completion)).value() shouldBe completion
        }
    }

    context("an answer that is none") {
        test("is refused with the member") {
            val table = mapOf(
                ReplyReader.tool(objectOf("{}")) to CONTENT,
                ReplyReader.tool(objectOf("""{"content":[1]}""")) to CONTENT,
                ReplyReader.tool(objectOf("""{"content":[{"type":"video"}]}""")) to "type",
                ReplyReader.tool(objectOf("""{"content":[{"type":"image","data":"a"}]}""")) to "",
                ReplyReader.resource(objectOf("""{"contents":[{"uri":"a"}]}""")) to "blob",
                ReplyReader.resource(objectOf("""{"contents":{}}""")) to "contents",
                ReplyReader.prompt(objectOf("""{"messages":[{"role":"system","content":{}}]}""")) to "role",
                ReplyReader.prompt(objectOf("""{"messages":[{"role":"user"}]}""")) to CONTENT,
                ReplyReader.completion(objectOf("""{"completion":[]}""")) to "completion",
            )
            table.forEach { [read, member] -> read.reason() shouldContain member }
        }
    }

    test("a structured result that is no object becomes a text") {
        val result = ReplyReader.tool(objectOf("""{"content":[],"structuredContent":[1,2]}""")).value()

        result.structured shouldBe null
        result.content shouldBe listOf(Content.Text("[1,2]"))
    }

    test("content stands for itself beside a structured result that is no object") {
        val text = """{"content":[{"type":"text","text":"a"}],"structuredContent":1}"""

        ReplyReader.tool(objectOf(text)).value().content shouldBe listOf(Content.Text("a"))
    }

    test("suggestions need no total") {
        val read = ReplyReader.completion(objectOf("""{"completion":{"values":["a",1]}}""")).value()

        read shouldBe Completion(listOf("a"))
    }

    test("more suggestions than allowed are cut off") {
        val values = List(MOST + 1) { number -> "\"$number\"" }.joinToString()
        val read = ReplyReader
            .completion(objectOf("""{"completion":{"values":[$values],"total":99999999999}}"""))
            .value()

        read.values.size shouldBe MOST
        read.hasMore shouldBe true
        read.total shouldBe null
    }
})
