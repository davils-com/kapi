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

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.MessageCodec
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.webhook.DeliveryVerifier
import com.davils.kapi.runtime.server.webhook.Verdict
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.server.routing.Route

private const val MALFORMED: Int = 400

private const val UNAUTHORIZED: Int = 401

private const val TOO_LARGE: Int = 413

private const val URI_TOO_LONG: Int = 414

private const val UNSUPPORTED: Int = 415

private const val UPGRADE_REQUIRED: Int = 426

private const val HEADERS_TOO_LARGE: Int = 431

private const val FAILED: Int = 500

private const val TINY: Int = 20

private const val MANY: Int = 5

private const val LONG: String = "a text that is longer than the limit of the test"

private const val INVALID_MESSAGE: String = "The server refused a request that is not what the document declares."

private val hook: Operation = Operation(name = "hook", method = "POST", path = PROBE, isDelivery = true) { reply(OK) }

private val upload: Operation = Operation(name = "upload", method = "POST", path = PROBE) { request ->
    val read = request.input().upload(isRequired = true)
    val length = read?.run { read { }.toString() }
    reply(OK) { header(name = "X-Length", value = length.orEmpty()) }
}

private val room: ChannelEndpoint<Note, Note> = ChannelEndpoint(
    name = "room",
    path = PROBE,
    receive = MessageCodec(Note.serializer()),
    send = MessageCodec(Note.serializer()),
) { }

private fun failing(name: String): Operation =
    Operation(name = name, method = "POST", path = "/$name") { error("broken") }

private suspend fun refused(
    routes: Route.() -> Unit,
    status: Int,
    query: String = "",
    request: HttpRequestBuilder.() -> Unit = {},
): RecordingLogger.Written {
    val logger = RecordingLogger()
    val settings: ServerSettingsBuilder.() -> Unit = {
        this.logger = logger
        verifier = DeliveryVerifier { _, _ -> Verdict.Refused("forged") }
        limits {
            maxRequestBytes = TINY.toLong()
            maxUploadBytes = TINY.toLong()
            maxQueryLength = TINY
        }
    }
    serve(settings = settings, routes = routes) {
        client.post(PROBE + query, request).status.value shouldBe status
    }
    val record = logger.records.single()
    record.fields["http.response.status_code"] shouldBe status.toString()
    return record
}

class RefusalLoggingTest : FunSpec({
    test("writes a webhook whose signature is wrong") {
        val record = refused({ operation(hook) }, UNAUTHORIZED)

        record.event.message shouldBe "The server refused a request whose caller it could not authorize."
    }

    test("writes a webhook and an upload it could not read") {
        val coded: HttpRequestBuilder.() -> Unit = {
            header(key = "Content-Encoding", value = "foo")
            setBody("x")
        }
        listOf(
            refused({ operation(hook) }, TOO_LARGE) { setBody(LONG) } to ServerCodes.TOO_LARGE,
            refused({ operation(hook) }, UNSUPPORTED, request = coded) to ServerCodes.UNSUPPORTED_ENCODING,
            refused({ operation(upload) }, TOO_LARGE) { setBody(LONG) } to ServerCodes.TOO_LARGE,
        ).forEach { [record, code] ->
            record.event.message shouldBe INVALID_MESSAGE
            record.fields["kapi.problem.code"] shouldBe "\"$code\""
        }
    }

    test("writes a query it could not read") {
        val long = refused({ operation(upload) }, URI_TOO_LONG, query = "?q=" + "a".repeat(TINY))
        val broken = refused({ operation(upload) }, MALFORMED, query = "?q=%ff")

        long.event.message shouldBe INVALID_MESSAGE
        broken.fields["kapi.violations"] shouldBe "1"
    }

    test("writes a request and a handshake with too many header fields") {
        listOf<Route.() -> Unit>({ operation(upload) }, { channel(room) }).forEach { routes ->
            val logger = RecordingLogger()
            val settings: ServerSettingsBuilder.() -> Unit = {
                this.logger = logger
                limits { maxHeaders = MANY }
            }
            serve(settings = settings, routes = routes) {
                val fields: HttpRequestBuilder.() -> Unit = {
                    repeat(MANY + 1) { index -> header(key = "X-Field-$index", value = "v") }
                }
                val statuses = listOf(client.post(PROBE, fields), client.get(PROBE, fields)).map { response ->
                    response.status.value
                }
                (HEADERS_TOO_LARGE in statuses) shouldBe true
            }
            val record = logger.records.single()
            record.event.message shouldBe INVALID_MESSAGE
        }
    }

    test("writes a channel that was asked for without an upgrade") {
        val logger = RecordingLogger()

        serve(settings = { this.logger = logger }, routes = { channel(room) }) {
            client.get(PROBE).status.value shouldBe UPGRADE_REQUIRED
        }

        val record = logger.records.single()
        record.event.message shouldBe INVALID_MESSAGE
    }

    test("writes the first failure of one operation although another one failed often") {
        val logger = RecordingLogger()

        serve(
            settings = { this.logger = logger },
            routes = {
                operation(failing("noisy"))
                operation(failing("quiet"))
            },
        ) {
            repeat(MANY) { client.post("/noisy").status.value shouldBe FAILED }
            client.post("/quiet").status.value shouldBe FAILED
        }

        val quiet = logger.records.filter { record -> record.fields["kapi.operation"] == "\"quiet\"" }
        quiet.map { record -> record.fields["kapi.occurrences"] } shouldBe listOf("1")
    }
})
