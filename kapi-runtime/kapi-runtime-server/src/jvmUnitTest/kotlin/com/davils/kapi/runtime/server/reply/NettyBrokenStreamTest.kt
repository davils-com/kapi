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

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.admission.AdmissionDecision
import com.davils.kapi.runtime.server.admission.OperationAdmission
import com.davils.kapi.runtime.server.admission.RecordingPermit
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.connected
import com.davils.kapi.runtime.server.fixture.isResetOverHttp2
import com.davils.kapi.runtime.server.fixture.onNetty
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kore.core.failure.attempted
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.shouldBe
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds

private const val CRLF: String = "\r\n"

private const val LAST_CHUNK: String = "0"

private const val SERVED: String = "HTTP/1.1 200 OK"

private const val DECLARED: Long = 7L

private const val FIRST: String = """{"text":"a"}"""

private val request: String =
    listOf("GET $PROBE HTTP/1.1", "Host: localhost", "Connection: close", "", "").joinToString(CRLF)

private suspend fun linesOf(input: ByteReadChannel): List<String> {
    val lines = mutableListOf<String>()
    attempted {
        while (true) lines += input.readLine() ?: break
    }
    return lines
}

private val broken: Flow<Note> = flow {
    emit(Note("a"))
    error("the producer broke")
}

private fun linesReply(notes: Flow<Note>): Reply = reply(OK) { lines(Note.serializer(), notes) }

private fun sized(vararg chunks: String): Reply = reply(OK) {
    val content = chunks.map(String::encodeToByteString)
    stream(MediaType.OctetStream, content.asFlow(), DECLARED)
}

private fun operationOf(answer: Reply): Operation = Operation(name = "probe", method = "GET", path = PROBE) { answer }

private suspend fun answerOf(answer: Reply, sent: String = request): List<String> {
    val answered = CompletableDeferred<List<String>>()
    onNetty(routes = { operation(operationOf(answer)) }) { port ->
        answered.complete(connected(port, sent) { input -> linesOf(input) })
    }
    return answered.await()
}

private fun quiet(ended: CompletableDeferred<Unit>): Flow<Note> = flow {
    emit(Note("a"))
    try {
        awaitCancellation()
    } finally {
        ended.complete(Unit)
    }
}

class NettyBrokenStreamTest : FunSpec({
    test("a stream whose producer fails is cut on Netty, and a whole one ends").config(timeout = 20.seconds) {
        val cut = answerOf(linesReply(broken))
        val whole = answerOf(linesReply(flowOf(Note("a"))))

        cut.first() shouldBe SERVED
        cut shouldNotContain LAST_CHUNK
        whole shouldContain FIRST
        whole.last { line -> line.isNotEmpty() } shouldBe LAST_CHUNK
    }

    test("a stream whose producer fails is reset over HTTP/2, and a whole one ends").config(timeout = 20.seconds) {
        val resets = listOf(broken, flowOf(Note("a"))).map { notes ->
            val found = CompletableDeferred<Boolean>()
            onNetty(routes = { operation(operationOf(linesReply(notes))) }) { port ->
                found.complete(isResetOverHttp2(port, PROBE))
            }
            found.await()
        }

        resets shouldBe listOf(true, false)
    }

    test("a stream gives its permit back once, when its client leaves and when its producer fails").config(
        timeout = 30.seconds,
    ) {
        val ended = CompletableDeferred<Unit>()
        listOf(quiet(ended), broken).forEach { notes ->
            val permit = RecordingPermit()
            val admission = OperationAdmission { _, _, _ -> AdmissionDecision.Admitted(permit) }

            onNetty(
                settings = { admission(admission) },
                routes = { operation(operationOf(linesReply(notes))) },
            ) { port ->
                connected(port, request) { input -> input.readLine() shouldBe SERVED }

                eventually(5.seconds) { permit.releases shouldBe 1 }
                permit.completions shouldBe emptyList()
            }
        }
        ended.isCompleted shouldBe true
    }

    test("a stream never sends more than its length, and one that ends too early closes the connection").config(
        timeout = 20.seconds,
    ) {
        val kept = request.replace(oldValue = "Connection: close$CRLF", newValue = "")
        val [long, short] = listOf(sized("line 1\n", "line 2\n"), sized("new\n")).map { answer ->
            answerOf(answer, sent = kept + kept)
        }

        long shouldNotContain "line 2"
        short.count { line -> line.startsWith("HTTP/1.1 ") } shouldBeLessThanOrEqualTo 1
    }
})
