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

package com.davils.kapi.mcp.testing.server

import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.testing.internal.Introductions
import com.davils.kapi.mcp.testing.internal.Record
import com.davils.kapi.mcp.testing.internal.Shared
import com.davils.kapi.mcp.testing.internal.Wire
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

private const val UNKNOWN: Int = -32_601

/**
 * A server of the Model Context Protocol that says what a test wants it to, also what no server should. It is the
 * [ServerLine] of a connection, so nothing leaves the process, and it keeps every request.
 *
 * A request is answered before the connection goes on, which makes a test deterministic. Safe to use from several
 * coroutines at once. It is test support and never belongs on a production class path.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)
public class FakeServer internal constructor(builder: FakeServerBuilder) : ServerLine {
    private val name: String = builder.name

    private val answers: Map<String, suspend (FakeRequest) -> FakeAnswer> =
        Introductions.of(builder) + builder.answers

    private val received: Record<FakeRequest> = Record()

    private val receiver: Shared<LineReceiver?> = Shared(null)

    private val questions: AtomicInt = AtomicInt(0)

    private val open: Shared<Map<String, CompletableDeferred<JsonObject>>> = Shared(emptyMap())

    /**
     * Every request and notification so far, in the order they came.
     *
     * @since 2.3.0
     */
    public val requests: List<FakeRequest> get() = received.entries

    /**
     * Whether a connection is open.
     *
     * @since 2.3.0
     */
    public val isOpen: Boolean get() = receiver.value != null

    /**
     * Returns what came with a method.
     *
     * @param method the method, such as `tools/call`.
     * @return the requests, in the order they came.
     * @since 2.3.0
     */
    public fun requestsOf(method: String): List<FakeRequest> = requests.filter { request -> request.method == method }

    override suspend fun open(receiver: LineReceiver): RemoteFailure? {
        this.receiver.exchange(receiver)
        return null
    }

    override suspend fun send(message: String): RemoteFailure? {
        val read = Wire.read(message)
        val request = Wire.requestOrNull(read)
        if (request == null) answered(read)
        request?.let { found -> answer(found) }
        return null
    }

    override suspend fun close() {
        receiver.exchange(null)
    }

    /**
     * Sends a notification of the server, such as `notifications/tools/list_changed`.
     *
     * @param method the method.
     * @param params the parameters; none by default.
     * @since 2.3.0
     */
    public suspend fun tell(method: String, params: JsonObject = JsonObject(emptyMap())) {
        say(Wire.notification(method, params))
    }

    /**
     * Asks the connection something and waits for its answer, as a server may that began with a handshake.
     *
     * @param method the method, such as `elicitation/create`.
     * @param params the parameters; none by default.
     * @return the message that answers, with a `result` or an `error`.
     * @since 2.3.0
     */
    public suspend fun ask(method: String, params: JsonObject = JsonObject(emptyMap())): JsonObject {
        val id = "fake-${questions.incrementAndFetch()}"
        val answer = CompletableDeferred<JsonObject>()
        open.change { known -> known + (id to answer) }
        try {
            say(Wire.request(JsonPrimitive(id), method, params))
            return answer.await()
        } finally {
            open.change { known -> known - id }
        }
    }

    /**
     * Sends a text as it is, whether it is a message or not. Without an open connection nothing happens.
     *
     * @param text the text, without a line break.
     * @since 2.3.0
     */
    public suspend fun say(text: String) {
        receiver.value?.receive(text)
    }

    /**
     * Ends the connection, as a server does that crashed. The next question opens it again.
     *
     * @since 2.3.0
     */
    public suspend fun end() {
        receiver.exchange(null)?.ended()
    }

    override fun toString(): String = "FakeServer(${SafeText.quoted(name)}, ${requests.size} requests)"

    private suspend fun answer(request: FakeRequest) {
        received.add(request)
        val id = request.id ?: return
        val answer = answers[request.method] ?: { FakeAnswer.Refusal(UNKNOWN, "The server does not know this") }
        Wire.answerOrNull(id, answer(request))?.let { text -> say(text) }
    }

    private fun answered(message: JsonObject) {
        val id = message["id"] as? JsonPrimitive ?: return
        open.value[id.content]?.complete(message)
    }

    internal companion object {
        const val STATELESS: String = "2026-07-28"
    }
}
