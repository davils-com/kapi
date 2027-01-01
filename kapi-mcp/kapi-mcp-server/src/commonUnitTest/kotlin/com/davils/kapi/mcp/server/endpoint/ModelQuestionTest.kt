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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.fixture.BAD_REQUEST
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.Session
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.within
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonObject

private const val CALL: String = "tools/call"

private const val ASKING: String = """{"name":"m_ask"}"""

private const val CAPABLE: String = """{"sampling":{},"roots":{}}"""

private const val SAID: String = """{"role":"assistant","content":{"type":"text","text":"Hm"},"model":"m"}"""

private const val FOLDERS: String = """{"roots":[{"uri":"file:///work"}]}"""

private const val INCAPABLE: Int = -32_021

private const val IS_ERROR: String = "isError"

private fun ownOf(capabilities: String): JsonObject =
    objectOf("""{"io.modelcontextprotocol/clientCapabilities":$capabilities}""")

private fun askingFor(vararg requests: InputRequest): Contribution = contribution("m") {
    tool("ask") {
        hints { isReadOnly = true }
        handle { call ->
            val context = call.context
            InputRequired(requests.toList()).takeIf { context.answers.isEmpty() }
                ?: ToolResult.text("${context.askable.sorted()} ${context.answers}")
        }
    }
}

private val sampling: InputRequest =
    InputRequest.Sampling(key = "s", messages = listOf(PromptMessage.user("Why?")), maxTokens = 1)

private val folders: InputRequest = InputRequest.Roots("r")

class ModelQuestionTest : FunSpec({
    test("a call asks for the model and the folders of the client") {
        serve(catalogOf(askingFor(sampling, folders))) { client ->
            val asked = client.result(stateless(method = CALL, params = ASKING, own = ownOf(CAPABLE)))
            val requests = asked.member("inputRequests")
            requests.within("s", "params").text("maxTokens") shouldBe "1"
            requests.values.map { request -> (request as JsonObject).text("method") } shouldBe
                listOf("sampling/createMessage", "roots/list")

            fun answered(model: String): JsonObject {
                val given = objectOf("""{"name":"m_ask","inputResponses":{"s":$model,"r":$FOLDERS}}""")
                val params = JsonObject(given + ("requestState" to asked.getValue("requestState")))
                return stateless(method = CALL, params = params.toString(), own = ownOf(CAPABLE))
            }
            val told = client.result(answered(SAID)).toString()
            told shouldContain "[Sampling, Roots]"
            told shouldContain "Sampled"
            told shouldContain "Roots(1 folders)"
            client.answered(answered("""{"action":"accept"}""")).code() shouldBe INVALID_PARAMS
        }
    }

    test("a client that has no model or no folders is told what it lacks") {
        val table = mapOf(
            "{}" to """{"sampling":{},"roots":{}}""",
            """{"roots":{}}""" to """{"sampling":{}}""",
            """{"sampling":{}}""" to """{"roots":{}}""",
        )
        serve(catalogOf(askingFor(sampling, folders))) { client ->
            table.forEach { [capabilities, lacking] ->
                val response = client.ask(stateless(method = CALL, params = ASKING, own = ownOf(capabilities)))
                response.status.value shouldBe BAD_REQUEST
                val answer = answerOf(response)
                answer.code() shouldBe INCAPABLE
                answer.within("error", "data", "requiredCapabilities") shouldBe objectOf(lacking)
            }
        }
    }

    test("a client with a handshake is asked while its call is open") {
        val table = mapOf(
            sampling to (SAID to "Sampled"),
            folders to (FOLDERS to "Roots(1 folders)"),
        )
        table.forEach { [request, reply] ->
            val [given, expected] = reply
            serve(catalogOf(askingFor(request))) { client ->
                val session = Session.begin(client, CAPABLE)
                val talk = session.talk(params = ASKING, said = """"result":$given""")
                talk.questions shouldHaveSize 1
                talk.answer.toString() shouldContain expected
                session.talk(params = ASKING, said = """"result":{}""").answer.text(IS_ERROR) shouldBe "true"
            }
        }
    }

    test("a client with a handshake that cannot be asked is not") {
        serve(catalogOf(askingFor(folders))) { client ->
            val talk = Session.begin(client).talk(params = ASKING, said = null)
            talk.questions.shouldBeEmpty()
            talk.answer.text(IS_ERROR) shouldBe "true"
        }
    }
})
