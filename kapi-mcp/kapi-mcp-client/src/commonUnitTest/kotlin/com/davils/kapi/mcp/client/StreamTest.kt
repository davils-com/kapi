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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.fixture.Asked
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.noteOf
import com.davils.kapi.mcp.client.fixture.textIn
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.jsonObject

private const val LAST_EVENT: String = "Last-Event-ID"

private const val CUT: String = "id: 7\nretry: 1\ndata:"

private const val KINDS: Int = 4

private fun progressOf(asked: Asked): String {
    val meta = asked.params.getValue("_meta").jsonObject
    return noteOf(name = "progress", params = """{"progressToken":${meta["progressToken"]},"progress":1}""")
}

class StreamTest : FunSpec({
    test("the progress of a call arrives while it runs") {
        val steps = mutableListOf<Double>()
        val foreign = """data: {"jsonrpc":"2.0","id":"other","result":{}}"""
        val question = """data: {"jsonrpc":"2.0","id":9,"method":"ping"}"""
        val site = Site.modern {
            on(CALL) { asked ->
                val note = progressOf(asked)
                Served.stream(": hello", "data:", note, foreign, question, "data: nonsense", asked.last(DONE), note)
            }
        }
        val context = callContext { onProgress { done, _, _ -> steps += done } }
        site.connected { connection ->
            connection.call(ECHO, context = context).value() shouldBe ToolResult.text("done")
        }
        steps shouldBe listOf(1.0)
    }

    test("an answer whose stream breaks off is lost without a session") {
        val site = Site.modern { on(CALL) { Served.stream(CUT) } }
        site.connected { connection ->
            val failure = connection.call(ECHO).failure()
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
        site.count(CALL) shouldBe 1
    }

    test("an answer whose stream breaks off is taken up again in a session") {
        val site = Site.older {
            on(CALL) { Served.stream(CUT) }
            on("GET") { asked ->
                val more = Served.stream("id: 8\ndata:")
                more.takeIf { isFirst(asked) } ?: Served.stream(last(CALL).last(DONE))
            }
        }
        site.connected { connection -> connection.call(ECHO).value() shouldBe ToolResult.text("done") }
        val resumed = site.asked.filter { asked -> asked.verb == "GET" }
        resumed.map { asked -> asked.header(LAST_EVENT) } shouldBe listOf("7", "8")
    }

    test("an answer that never comes is given up") {
        val site = Site.older {
            on(CALL) { Served.stream(CUT) }
            on("GET") { Served.stream("id: 9\ndata:") }
        }
        site.connected({ limits { maxResumptions = 2 } }) { connection ->
            val failure = connection.call(ECHO).failure()
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
        site.count("GET") shouldBe 2
    }

    test("an answer without a name for its events cannot be taken up again") {
        val site = Site.older { on(CALL) { Served.stream(noteOf("message")) } }
        site.connected { connection ->
            val failure = connection.call(ECHO).failure()
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
        site.count("GET") shouldBe 0
    }

    test("a change the server tells about is asked for") {
        val site = Site.older {
            on(CALL) { asked ->
                Served.stream(
                    noteOf("tools/list_changed"),
                    noteOf("prompts/list_changed"),
                    noteOf("resources/list_changed"),
                    noteOf(name = "resources/updated", params = """{"uri":"a:1"}"""),
                    noteOf("resources/updated"),
                    noteOf("other"),
                    asked.last(DONE),
                )
            }
        }
        site.connected { connection ->
            val kinds = coroutineScope {
                val changes = async(start = CoroutineStart.UNDISPATCHED) { connection.changes.take(KINDS).toList() }
                connection.call(ECHO).value()
                changes.await()
            }
            kinds shouldBe DefinitionKind.entries.filter { kind -> kind != DefinitionKind.Instructions }.sortedBy(
                ::orderOf,
            )
            connection.tools().value()
        }
        site.count(LIST) shouldBe 2
    }

    test("a question of the server is declined") {
        val declined = CompletableDeferred<Asked>()
        val site = Site.older {
            on(CALL) { asked ->
                val question = """data: {"jsonrpc":"2.0","id":4,"method":"sampling/createMessage","params":{}}"""
                Served.stream(question, asked.last(DONE))
            }
            on("POST") { asked ->
                declined.complete(asked)
                Served.TAKEN
            }
        }
        site.connected { connection ->
            connection.call(ECHO).value()
            val error = declined.await().json.getValue("error")
            textIn(error.jsonObject, "code") shouldBe "-32601"
        }
    }
})

private fun orderOf(kind: DefinitionKind): Int =
    listOf(DefinitionKind.Tool, DefinitionKind.Prompt, DefinitionKind.Resource, DefinitionKind.Template).indexOf(kind)
