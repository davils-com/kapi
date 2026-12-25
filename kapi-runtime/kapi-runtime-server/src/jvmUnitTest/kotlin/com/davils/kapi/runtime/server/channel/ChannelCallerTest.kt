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

package com.davils.kapi.runtime.server.channel

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.channel
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kapi.runtime.server.fixture.answerOf
import com.davils.kapi.runtime.server.fixture.connected
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.security.ApiKeyAuthorizer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

private const val KEY: String = "key"

private const val CRLF: String = "\r\n"

private val handshake: String = listOf(
    "GET /room HTTP/1.1",
    "Host: localhost",
    "Upgrade: websocket",
    "Connection: Upgrade",
    "Sec-WebSocket-Version: 13",
    "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
    "X-Key: synthetic",
    "",
    "",
).joinToString(CRLF)

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private val room: ChannelEndpoint<Note, Note> = ChannelEndpoint(
    name = "room",
    path = "/room",
    receive = notes,
    send = notes,
    security = listOf(listOf(SchemeUse(KEY, CredentialSource.Header("X-Key")))),
) { }

private suspend fun statusesOf(times: Int, settings: ServerSettingsBuilder.() -> Unit): List<String> {
    val statuses = mutableListOf<String>()
    onCio(settings = settings, routes = { channel(room) }) { port ->
        repeat(times) {
            val answer = connected(port, handshake) { input -> answerOf(input) }
            statuses += answer.substringAfter(' ').substringBefore(' ')
        }
    }
    return statuses
}

class ChannelCallerTest : FunSpec({
    test("a handshake whose credential cannot be checked is unavailable, not refused").config(timeout = 20.seconds) {
        val logger = RecordingLogger()

        statusesOf(times = 1) {
            this.logger = logger
            authorizer(KEY, ApiKeyAuthorizer { error("down") })
        } shouldBe listOf("503")
        logger.records.map { record -> record.event.message } shouldContain
            "The server could not check the credentials of a request."
    }

    test("a handshake is not checked any more once too many credentials failed").config(timeout = 20.seconds) {
        val logger = RecordingLogger()
        val checked = mutableListOf<String>()

        statusesOf(times = 2) {
            this.logger = logger
            authenticationLimit(failures = 1)
            authorizer(
                KEY,
                ApiKeyAuthorizer { key ->
                    checked += key.reveal()
                    null
                },
            )
        } shouldBe listOf("401", "429")
        checked shouldBe listOf("synthetic")
        logger.records.map { record -> record.event.message } shouldContain
            "The server refused a request because too many credentials of its address failed."
    }
})
