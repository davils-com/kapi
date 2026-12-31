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

package com.davils.kapi.mcp.protocol.core.request

import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.problem
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonPrimitive

private const val THOUSAND: Long = 1_000

private const val PROMPT: String = """"ref":{"type":"ref/prompt","name":"p"}"""

private const val ARGUMENT: String = """"argument":{"name":"a","value":"v"}"""

class ParamsReaderTest : FunSpec({
    test("the parameters of a tool") {
        val full = ParamsReader.tool(objectOf("""{"name":"t","arguments":{"a":1}}""")).value()
        full.name shouldBe "t"
        full.arguments shouldBe objectOf("""{"a":1}""")
        ParamsReader.tool(objectOf("""{"name":"t"}""")).value().arguments shouldBe objectOf("{}")
        ParamsReader.tool(objectOf("""{"name":1}""")).problem() shouldContain "name"
        ParamsReader.tool(objectOf("{}")).problem() shouldContain "name"
        ParamsReader.tool(objectOf("""{"name":"t","arguments":1}""")).problem() shouldContain "arguments"
    }

    test("the parameters of a prompt") {
        val full = ParamsReader.prompt(objectOf("""{"name":"p","arguments":{"a":"1"}}""")).value()
        full.name shouldBe "p"
        full.arguments shouldBe mapOf("a" to "1")
        ParamsReader.prompt(objectOf("""{"name":"p"}""")).value().arguments shouldBe emptyMap()
        ParamsReader.prompt(objectOf("""{"name":"p","arguments":{"a":1}}""")).problem() shouldContain "strings"
        ParamsReader.prompt(objectOf("""{"name":"p","arguments":[]}""")).problem() shouldContain "strings"
    }

    test("a URI and a cursor") {
        ParamsReader.uri(objectOf("""{"uri":"a:b"}""")).value() shouldBe "a:b"
        ParamsReader.uri(objectOf("{}")).problem() shouldContain "uri"
        ParamsReader.task(objectOf("""{"taskId":"a"}""")).value() shouldBe "a"
        ParamsReader.task(objectOf("""{"taskId":1}""")).problem() shouldContain "taskId"
        ParamsReader.cursor(objectOf("""{"cursor":"c"}""")).value() shouldBe "c"
        ParamsReader.cursor(objectOf("{}")).value() shouldBe null
        ParamsReader.cursor(objectOf("""{"cursor":null}""")).problem() shouldContain "cursor"
    }

    test("the request a notification ends, however its id is written") {
        fun endedBy(params: String, method: String = "notifications/cancelled"): JsonPrimitive? =
            ParamsReader.cancelledBy(Message.Notification(method, objectOf(params)))
        endedBy("""{"requestId":1e3}""") shouldBe JsonPrimitive(THOUSAND)
        endedBy("""{"requestId":"1"}""") shouldBe JsonPrimitive("1")
        listOf("{}", """{"requestId":[]}""", """{"requestId":null}""", """{"requestId":1.5}""").forEach { params ->
            endedBy(params) shouldBe null
        }
        endedBy("""{"requestId":1}""", method = "notifications/progress") shouldBe null
        ParamsReader.cancelledBy(Message.Request(JsonPrimitive(1), "ping", objectOf("{}"))) shouldBe null
    }

    test("what a completion is for") {
        val prompt = ParamsReader.completion(objectOf("""{$PROMPT,$ARGUMENT,"context":{"arguments":{"b":"w"}}}"""))
        val query = prompt.value()
        query.target shouldBe CompletionTarget.Prompt("p")
        query.argument shouldBe "a"
        query.value shouldBe "v"
        query.resolved shouldBe mapOf("b" to "w")
        val template = ParamsReader.completion(objectOf("""{"ref":{"type":"ref/resource","uri":"u"},$ARGUMENT}"""))
        template.value().target shouldBe CompletionTarget.Template("u")
        ParamsReader.completion(objectOf("""{$PROMPT,$ARGUMENT,"context":{}}""")).value().resolved shouldBe emptyMap()
    }

    test("a completion that is for nothing") {
        val references = listOf("1", "{}", """{"type":"ref/other","name":"p"}""", """{"type":"ref/prompt"}""")
        (references + """{"type":"ref/resource","uri":1}""").forEach { reference ->
            ParamsReader.completion(objectOf("""{"ref":$reference,$ARGUMENT}""")).problem() shouldContain "ref"
        }
        listOf("1", "{}", """{"name":"a"}""", """{"value":"v"}""", """{"name":"a","value":1}""").forEach { argument ->
            ParamsReader.completion(objectOf("""{$PROMPT,"argument":$argument}""")).problem() shouldContain "argument"
        }
        listOf("1", """{"arguments":1}""", """{"arguments":{"a":1}}""").forEach { context ->
            val read = ParamsReader.completion(objectOf("""{$PROMPT,$ARGUMENT,"context":$context}"""))
            read.problem() shouldContain "context"
        }
    }
})
