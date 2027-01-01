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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.client.connection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonElement

internal const val LINE: String = "line"

internal class Program(private val answers: suspend Program.(Asked) -> String?) : ServerLine {
    private val calls: MutableStateFlow<List<Asked>> = MutableStateFlow(emptyList())

    val asked: List<Asked> get() = calls.value

    var opened: Int = 0
        private set

    var closed: Int = 0
        private set

    private var receiver: LineReceiver? = null

    private val heard: MutableMap<JsonElement, () -> Unit> = mutableMapOf()

    override suspend fun open(receiver: LineReceiver): RemoteFailure? {
        opened += 1
        this.receiver = receiver
        return null
    }

    override suspend fun send(message: String): RemoteFailure? {
        val found = Asked(verb = LINE, url = "", body = message)
        calls.update { known -> known + found }
        if (found.method == LINE) heard[found.id]?.invoke()
        answers(found)?.let { answer -> say(answer) }
        return null
    }

    override suspend fun close() {
        closed += 1
        receiver = null
    }

    suspend fun say(message: String) {
        receiver?.receive(message)
    }

    suspend fun end() {
        val left = receiver
        receiver = null
        left?.ended()
    }

    fun onAnswer(id: JsonElement, heard: () -> Unit) {
        this.heard[id] = heard
    }

    fun methods(): List<String> = asked.map(Asked::method)

    fun connected(configure: ConnectionSettingsBuilder.() -> Unit = {}): Connection = connection(this, SERVER) {
        waitLong()
        configure()
    }

    companion object {
        private val results: Map<String, String> = mapOf(
            DISCOVER to discovered(),
            LIST to toolsOf(toolOf(), timeToLive = MINUTE),
            CALL to DONE,
        )

        fun older(call: suspend Program.() -> String): Program = Program { asked ->
            val refused = asked.refusal(code = -32_601).body.takeIf { asked.method == DISCOVER }
            val greeted = asked.result(GREETED).body.takeIf { asked.method == INITIALIZE }
            val called = takeIf { asked.method == CALL }?.let { asked.result(call()).body }
            refused ?: greeted ?: called ?: answerOf(asked)
        }

        fun answerOf(asked: Asked): String? = results[asked.method]?.let { result -> asked.result(result).body }
    }
}
