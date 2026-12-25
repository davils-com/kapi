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

package com.davils.kapi.codegen.core.asyncapi

import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.asyncapi.fixture.Compiler
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.asyncapi.fixture.routesOf
import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.MessageCodec
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validate
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val ROUTES: String = "com.example.feed.server.FeedRoutes"

private const val PAYLOAD: String = "PAYLOAD"

private val lines: List<String> = listOf(
    "asyncapi: 3.0.0",
    "info: {title: Feed, version: '1'}",
    "defaultContentType: application/json",
    "servers: {live: {host: example.com, protocol: wss}}",
    "channels:",
    "  feed:",
    "    address: /feed",
    "    messages: $PAYLOAD",
    "operations:",
    $$"  take: {action: receive, channel: {$ref: '#/channels/feed'}}",
    "components:",
    "  schemas:",
    "    Note: {type: object, required: [text], properties: {text: {type: string, maxLength: 3}}}",
    "    Kind: {type: object, required: [type], properties: {type: {const: kind}, size: {type: integer, maximum: 5}}}",
    "    Word: {type: object, required: [type], properties: {type: {const: word}}}",
)

private suspend fun filesOf(messages: String): List<GeneratedFile> {
    val text = lines.joinToString("\n").replace(oldValue = PAYLOAD, newValue = messages)
    return generationOf("feed.yaml", text).shouldBeInstanceOf<Generation.Generated>().files
}

private fun <T> messageOf(codec: MessageCodec<T>, text: String): T? = try {
    Json.decodeFromString(codec.serializer, text)
} catch (_: SerializationException) {
    null
}

private fun <T> isKept(codec: MessageCodec<T>, text: String): Boolean {
    val message = messageOf(codec, text) ?: return false
    val ruled = object : Validatable {
        override fun ValidationScope.validate() {
            codec.rule?.invoke(this, message)
        }
    }
    val subjects = listOfNotNull(ruled, message as? Validatable)
    return subjects.all { subject -> subject.validate("message").isValid }
}

private fun codecOf(type: Class<*>): MessageCodec<*> {
    val channels = routesOf(type).channels
    return channels.map(ChannelEndpoint<*, *>::receive).single()
}

private suspend fun keptOf(messages: String, vararg texts: String): List<Boolean> {
    val compilation = Compiler.compile(filesOf(messages))
    compilation.messages shouldBe ""
    return compilation.loaded(ROUTES) { type -> texts.map { text -> isKept(codecOf(type), text) } }
}

class MessageRulesTest : FunSpec({
    test("a server checks a message that is a list, a text or one of several by the rules of its schema") {
        keptOf(
            $$"{notes: {payload: {type: array, maxItems: 1, items: {$ref: '#/components/schemas/Note'}}}}",
            """[{"text":"abc"}]""",
            """[{"text":"abcd"}]""",
            """[{"text":"a"},{"text":"b"}]""",
        ) shouldBe listOf(true, false, false)
        keptOf("{word: {payload: {type: string, pattern: '^a'}}}", """"ab"""", """"b"""") shouldBe listOf(true, false)
        keptOf(
            $$"{kind: {payload: {$ref: '#/components/schemas/Kind'}}, " +
                $$"word: {payload: {$ref: '#/components/schemas/Word'}}}",
            """{"type":"kind","size":5}""",
            """{"type":"kind","size":6}""",
            """{"type":"word"}""",
        ) shouldBe listOf(true, false, true)
    }

    test("a server checks what a message inherits through allOf") {
        val open = "{type: object, properties: {text: {type: string}}}"

        keptOf(
            "{note: {payload: {allOf: [$open, {required: [text]}]}}}",
            """{"text":"a"}""",
            "{}",
        ) shouldBe listOf(true, false)
    }
})
