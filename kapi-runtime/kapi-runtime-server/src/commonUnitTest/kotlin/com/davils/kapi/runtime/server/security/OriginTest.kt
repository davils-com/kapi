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

package com.davils.kapi.runtime.server.security

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.ServerViolationCodes
import com.davils.kapi.runtime.server.channel
import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.MessageCodec
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kore.core.principal.principal
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

private const val CRLF: String = "\r\n"

private const val SCHEME: String = "session"

private const val EVIL: String = "https://evil.example"

private const val APP: String = "https://app.example"

private const val OPENED: String = "101"

private const val REFUSED: String = "403"

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private val upgrade: List<String> = listOf(
    "GET /mail HTTP/1.1",
    "Host: mail.example",
    "Upgrade: websocket",
    "Connection: Upgrade",
    "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
    "Sec-WebSocket-Version: 13",
    "Cookie: sid=alice",
    "Authorization: Bearer alice",
)

private fun mail(source: CredentialSource): ChannelEndpoint<Note, Note> = ChannelEndpoint(
    name = "mail",
    path = "/mail",
    receive = notes,
    send = notes,
    security = listOf(listOf(SchemeUse(SCHEME, source))),
) { }

private suspend fun statusesOf(
    source: CredentialSource,
    origins: List<String?>,
    settings: ServerSettingsBuilder.() -> Unit = {},
): List<String> {
    val statuses = mutableListOf<String>()
    onCio(
        settings = {
            authorizer(SCHEME, Authorizer { Authorization.Granted(principal("alice")) })
            settings()
        },
        routes = { channel(mail(source)) },
    ) { port ->
        origins.forEach { origin ->
            val lines = upgrade + listOfNotNull(origin?.let { value -> "Origin: $value" }, "", "")
            val line = statusLineOf(port, lines.joinToString(CRLF))
            statuses += line.split(' ')[1]
        }
    }
    return statuses
}

class OriginTest : FunSpec({
    val cookie = CredentialSource.Cookie("sid")

    test("a channel that a browser authenticates by itself opens only for its own origin").config(
        timeout = 20.seconds,
    ) {
        val origins = listOf(EVIL, "null", "", "https://mail.example", "http://mail.example:80", null)
        val expected = listOf(REFUSED, REFUSED, REFUSED, OPENED, OPENED, OPENED)

        statusesOf(cookie, origins) shouldBe expected
    }

    test("the pages of an allowed origin open it as well").config(timeout = 20.seconds) {
        statusesOf(cookie, listOf(APP, EVIL)) { allowedOrigins = setOf(APP) } shouldBe listOf(OPENED, REFUSED)
        statusesOf(cookie, listOf(EVIL)) { allowedOrigins = setOf("*") } shouldBe listOf(OPENED)
    }

    test("a channel whose credential no browser sends by itself asks for no origin unless some are allowed").config(
        timeout = 20.seconds,
    ) {
        statusesOf(CredentialSource.Bearer, listOf(EVIL)) shouldBe listOf(OPENED)
        statusesOf(CredentialSource.Bearer, listOf(EVIL)) { allowedOrigins = emptySet() } shouldBe listOf(REFUSED)
    }

    test("an allowed origin with a path, without a scheme or in upper case is refused") {
        listOf("https://app.example/", "app.example", "https://App.example", "https://", "").forEach { origin ->
            val builder = ServerSettingsBuilder()
            builder.allowedOrigins = setOf(origin)
            val failure = shouldThrow<ValidationException> { builder.build() }

            val violation = failure.report.violations.single()
            violation.code shouldBe ServerViolationCodes.ORIGIN_INVALID
        }
    }
})
