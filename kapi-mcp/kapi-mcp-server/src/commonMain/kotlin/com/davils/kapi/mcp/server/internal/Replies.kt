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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration

internal class Replies(private val heartbeat: Duration?) {
    val accepted: Reply = reply(HttpStatus.ACCEPTED)

    suspend fun answering(
        method: String,
        messages: Flow<Outgoing>,
        headers: List<Pair<String, String>> = emptyList(),
    ): Reply = when (isStreamed(method)) {
        true -> streaming(messages, headers)
        false -> single(messages, headers)
    }

    fun isStreamed(method: String): Boolean = method in streamed

    fun answered(answer: Outgoing, headers: List<Pair<String, String>> = emptyList()): Reply =
        json(answer.status, answer.text, headers)

    fun streaming(messages: Flow<Outgoing>, headers: List<Pair<String, String>> = emptyList()): Reply =
        reply(HttpStatus.OK) {
            headers.forEach { [name, value] -> header(name, value) }
            header(name = "X-Accel-Buffering", value = "no")
            events(heartbeat) { messages.collect { message -> send(message.toEvent()) } }
        }

    fun refused(refusal: Refusal, id: JsonPrimitive = JsonNull): Reply =
        written(refusal.status, Message.Answer(id, Outcome.Failure(refusal.failure)), refusal.headers)

    fun written(status: Int, answer: Message.Answer, headers: List<Pair<String, String>> = emptyList()): Reply =
        json(status, answer.toJson().toString(), headers)

    private suspend fun single(messages: Flow<Outgoing>, headers: List<Pair<String, String>>): Reply {
        val answer = messages.firstOrNull { message -> message.isAnswer } ?: return accepted
        return answered(answer, headers)
    }

    private fun json(status: Int, text: String, headers: List<Pair<String, String>>): Reply = reply(status) {
        headers.forEach { [name, value] -> header(name, value) }
        bytes(MediaType.Json, text.encodeToByteString())
    }

    private companion object {
        val streamed: Set<String> = setOf(
            MethodNames.CALL_TOOL,
            MethodNames.READ_RESOURCE,
            MethodNames.GET_PROMPT,
            MethodNames.LISTEN,
        )
    }
}
