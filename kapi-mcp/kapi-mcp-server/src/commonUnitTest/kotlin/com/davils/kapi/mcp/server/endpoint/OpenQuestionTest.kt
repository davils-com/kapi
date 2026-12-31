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
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.fixture.ASK
import com.davils.kapi.mcp.server.fixture.SAYING_ADA
import com.davils.kapi.mcp.server.fixture.Session
import com.davils.kapi.mcp.server.fixture.Talk
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.serverProfile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.milliseconds

private const val ASKING: String = """{"name":"$ASK"}"""

private const val FORMS: String = """{"elicitation":{}}"""

private const val EVERYTHING: String = """{"elicitation":{"form":{},"url":{}}}"""

private const val ADA: String = """"result":$SAYING_ADA"""

private const val BROKEN: String = """"error":{"code":-32602,"message":"no"}"""

private const val ODD: String = """"result":{"action":"none"}"""

private val stubborn: Contribution = contribution("s") {
    tool("ask") {
        hints { isReadOnly = true }
        handle { call ->
            val answers = call.context.answers
            InputRequired(listOf("a", "b").map(::linkOf)).takeIf { answers.isEmpty() }
                ?: ToolResult.text(answers.toString())
        }
    }
}

private fun linkOf(key: String): InputRequest =
    InputRequest.Link(key = key, message = "Visit", url = "https://example.com/$key")

private suspend fun failing(times: Int, said: String?, capabilities: String = FORMS, profile: ServerProfile) {
    serve(profile = profile) { client ->
        val session = Session.begin(client, capabilities)
        val talk = session.talk(params = ASKING, said = said)
        talk.answer.text("isError") shouldBe "true"
        talk.questions shouldHaveSize times
    }
}

class OpenQuestionTest : FunSpec({
    context("a client with a handshake") {
        test("is asked while its call is open") {
            serve { client ->
                val session = Session.begin(client, FORMS)
                val talk = session.talk(params = ASKING, said = ADA)
                val question = talk.questions.single().member("params")
                question.text("message") shouldBe "Which name?"
                talk.answer.toString() shouldContain "Hello Ada"
            }
        }

        test("may let its user refuse") {
            serve { client ->
                val session = Session.begin(client, FORMS)
                val talk = session.talk(params = ASKING, said = """"result":{"action":"decline"}""")
                talk.answer.toString() shouldContain "nobody"
            }
        }

        test("that cannot ask, or fails to, gets a call that failed") {
            val once = serverProfile(name = "notes", version = "1") { questions { maxRounds = 0 } }
            val hasty = serverProfile(name = "notes", version = "1") { questions { timeout = 50.milliseconds } }

            failing(times = 0, said = null, capabilities = "{}", profile = profile)
            failing(times = 0, said = null, profile = once)
            failing(times = 1, said = null, profile = hasty)
            failing(times = 1, said = BROKEN, profile = profile)
            failing(times = 1, said = ODD, profile = profile)
        }

        test("is asked to visit a page, and nothing more once its user closed a question") {
            suspend fun told(capabilities: String, action: String): Talk {
                val talks = mutableListOf<Talk>()
                serve(catalogOf(stubborn)) { client ->
                    val session = Session.begin(client, capabilities)
                    talks += session.talk(params = """{"name":"s_ask"}""", said = """"result":{"action":"$action"}""")
                }
                return talks.single()
            }

            val cancelled = told(capabilities = EVERYTHING, action = "cancel")
            val asked = cancelled.questions.single().member("params")
            asked.text("url") shouldBe "https://example.com/a"
            asked.text("elicitationId").isEmpty() shouldBe false
            cancelled.answer.toString() shouldContain "b=Cancelled"
            told(capabilities = EVERYTHING, action = "accept").questions shouldHaveSize 2
            told(capabilities = FORMS, action = "accept").questions.shouldBeEmpty()
        }
    }
})
