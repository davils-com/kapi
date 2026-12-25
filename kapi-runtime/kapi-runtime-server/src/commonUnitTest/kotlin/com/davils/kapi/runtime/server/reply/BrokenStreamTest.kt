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

package com.davils.kapi.runtime.server.reply

import com.davils.kapi.runtime.core.framing.ServerSentEvent
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.answerToCut
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds

private const val CRLF: String = "\r\n"

private const val LAST_CHUNK: String = CRLF + "0" + CRLF + CRLF

private val request: String = listOf("GET $PROBE HTTP/1.1", "Host: localhost", "", "").joinToString(CRLF)

private fun <T> failing(first: T): Flow<T> = flow {
    emit(first)
    error("the producer broke")
}

private suspend fun answerOf(reply: Reply): String {
    var answer = ""
    onCio(routes = { operation(Operation(name = "probe", method = "GET", path = PROBE) { reply }) }) { port ->
        answer = answerToCut(port, request)
    }
    return answer
}

class BrokenStreamTest : FunSpec({
    test("a stream whose producer fails never ends like a whole one").config(timeout = 20.seconds) {
        val broken = listOf(
            reply(OK) { stream(MediaType.OctetStream, failing("ab".encodeToByteString())) },
            reply(OK) { lines(Note.serializer(), failing(Note("a"))) },
            reply(OK) { events(Note.serializer(), failing(Note("a"))) },
            reply(OK) {
                events {
                    send(ServerSentEvent(data = "one"))
                    error("the producer broke")
                }
            },
        )

        broken.forEach { reply -> answerOf(reply) shouldNotContain LAST_CHUNK }
        answerOf(reply(OK) { lines(Note.serializer(), flowOf(Note("a"))) }) shouldContain LAST_CHUNK
    }
})
