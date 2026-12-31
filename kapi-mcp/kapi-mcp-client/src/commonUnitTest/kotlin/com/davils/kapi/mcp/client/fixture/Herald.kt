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
import com.davils.kapi.mcp.client.listening.ListeningSettingsBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal const val LISTEN: String = "subscriptions/listen"

internal const val CANCELLED: String = "notifications/cancelled"

internal const val TELLING: String =
    """{"tools":{"listChanged":true},"prompts":{"listChanged":true},""" +
        """"resources":{"listChanged":true,"subscribe":true},"completions":{}}"""

private const val SUBSCRIPTION: String = "io.modelcontextprotocol/subscriptionId"

internal class Herald(
    capabilities: String = TELLING,
    answer: suspend Program.(Asked) -> String? = { asked -> Program.answerOf(asked) },
    listen: suspend Herald.(Asked) -> Unit = { asked -> agree(asked) },
) {
    private val calls: MutableStateFlow<List<Asked>> = MutableStateFlow(emptyList())

    val program: Program = Program { asked ->
        calls.update { known -> known + asked }
        if (asked.method == LISTEN) listen(asked)
        val found = asked.result(discovered(capabilities)).body.takeIf { asked.method == DISCOVER }
        found ?: takeUnless { asked.method == LISTEN }?.answer(asked)
    }

    val listeners: List<Asked> get() = calls.value.filter { asked -> asked.method == LISTEN }

    fun connected(configure: ConnectionSettingsBuilder.() -> Unit = {}): Connection = program.connected {
        listening { hurry() }
        configure()
    }

    suspend fun agree(asked: Asked, granted: JsonElement = asked.params.getValue("notifications")) {
        val params = """{"notifications":$granted}"""
        tell(name = "subscriptions/acknowledged", params = params, id = asked.id)
    }

    suspend fun tell(name: String, params: String = "{}", id: JsonElement = listeners.last().id) {
        val meta = JsonObject(mapOf("_meta" to JsonObject(mapOf(SUBSCRIPTION to id))))
        program.say(noteOf(name, JsonObject(objectOf(params) + meta).toString()).removePrefix("data: "))
    }

    suspend fun finish(asked: Asked) {
        program.say(asked.result("""{"resultType":"complete"}""").body)
    }

    suspend fun refuse(asked: Asked, code: Int) {
        program.say(asked.refusal(code).body)
    }

    suspend fun awaitCancelled(asked: Asked) {
        calls.first { known -> known.any { call -> call.method == CANCELLED && call.params["requestId"] == asked.id } }
    }

    suspend fun awaitCall(method: String, uri: String) {
        calls.first { known -> known.any { call -> call.method == method && call.params["uri"] == JsonPrimitive(uri) } }
    }
}

internal fun ListeningSettingsBuilder.hurry(pause: Duration = 1.milliseconds) {
    settle = Duration.ZERO
    minPause = pause
    maxPause = pause
}
