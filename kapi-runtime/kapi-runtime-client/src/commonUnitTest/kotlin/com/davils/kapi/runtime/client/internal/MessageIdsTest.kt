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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.channel.Correlation
import com.davils.kapi.runtime.client.channel.fixture.Message
import com.davils.kapi.runtime.client.channel.fixture.ThrowingCodec
import com.davils.kapi.runtime.core.codec.Codec
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val codec: Codec = requireNotNull(Codecs.Default.codecFor(MediaType.Json))

private val byField: Correlation<Any?, Any?> = Correlation.json(
    sent = { json -> json.jsonObject["id"]?.run { jsonPrimitive.content } },
    received = { json -> json.jsonObject["re"]?.run { jsonPrimitive.content } },
)

private val message: Message = Message(text = "a", id = "1")

private val bytes: ByteString = """{"id":"2","re":"3"}""".encodeToByteString()

class MessageIdsTest : FunSpec({
    test("are read from the message, or from its JSON when the correlation says so") {
        val typed = Correlation<Message, Message>(sent = { found -> found.id }, received = { found -> found.text })
        val ofMessage = MessageIds(typed, codec)
        val ofJson = MessageIds<Message, Message>(byField, codec)

        ofMessage.sent(message, bytes) shouldBe "1"
        ofMessage.received(message, bytes) shouldBe "a"
        ofJson.sent(message, bytes) shouldBe "2"
        ofJson.received(message, bytes) shouldBe "3"
    }

    test("are none without a correlation, and without JSON the codec could write or read") {
        val none = MessageIds<Message, Message>(correlation = null, codec = codec)
        val ofJson = MessageIds<Message, Message>(byField, codec)
        val broken = MessageIds<Message, Message>(byField, ThrowingCodec())

        none.sent(message, bytes) shouldBe null
        none.received(message, bytes) shouldBe null
        ofJson.sent(message, bytes = null) shouldBe null
        ofJson.received(message, "nope".encodeToByteString()) shouldBe null
        ofJson.received(message, "[]".encodeToByteString()) shouldBe null
        broken.sent(message, bytes) shouldBe null
    }
})
