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

package com.davils.kapi.mcp.server.fixture

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readLine
import kotlinx.serialization.json.JsonObject

private const val EVENT: String = "data: {"

private const val ANSWER: String = "result"

internal class Session private constructor(private val client: Visitor, val id: String) {
    suspend fun tell(message: JsonObject): Int = client.tell(message, id).status.value

    suspend fun ask(method: String, params: String = "{}"): JsonObject =
        answerOf(client.tell(message(method = method, params = params), id))

    suspend fun <T> listen(block: suspend (ByteReadChannel) -> T): T {
        val call = client.preparedGet {
            accepting()
            header(key = SESSION, value = id)
        }
        return call.execute { response -> block(response.bodyAsChannel()) }
    }

    suspend fun <T> open(message: JsonObject, block: suspend (ByteReadChannel) -> T): T {
        val call = client.preparedPost {
            sending(message.toString())
            header(key = SESSION, value = id)
        }
        return call.execute { response -> block(response.bodyAsChannel()) }
    }

    suspend fun talk(params: String, said: String?): Talk {
        val questions = mutableListOf<JsonObject>()
        val answer = open(message(method = "tools/call", params = params)) { lines ->
            var heard = heardIn(lines)
            while (ANSWER !in heard) {
                heard.takeIf { found -> found.text("method") in asked }?.let { question ->
                    questions += question
                    answer(question, said)
                }
                heard = heardIn(lines)
            }
            heard.member(ANSWER)
        }
        return Talk(questions, answer)
    }

    private suspend fun answer(question: JsonObject, said: String?) {
        val content = said ?: return
        val answer = objectOf("""{"jsonrpc":"2.0",$content}""") + ("id" to question.getValue("id"))
        tell(JsonObject(answer)) shouldBe ACCEPTED
    }

    companion object {
        const val ELICIT: String = "elicitation/create"

        private val asked: Set<String> = setOf(ELICIT, "sampling/createMessage", "roots/list")

        suspend fun begin(client: Visitor, capabilities: String = "{}"): Session {
            val name = """{"name":"probe","version":"1"}"""
            val params = """{"protocolVersion":"$HANDSHAKE","capabilities":$capabilities,"clientInfo":$name}"""
            val begun = client.tell(message(method = "initialize", params = params))
            val session = Session(client, begun.headers[SESSION].shouldNotBeNull())
            session.tell(message(method = "notifications/initialized", id = null)) shouldBe ACCEPTED
            return session
        }

        suspend fun heardIn(lines: ByteReadChannel): JsonObject {
            var line = lines.readLine().shouldNotBeNull()
            while (!line.startsWith(EVENT)) line = lines.readLine().shouldNotBeNull()
            return objectOf(line.substringAfter(' '))
        }
    }
}
