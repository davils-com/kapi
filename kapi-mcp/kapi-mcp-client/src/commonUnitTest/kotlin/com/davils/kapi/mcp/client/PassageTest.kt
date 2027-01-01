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

import com.davils.kapi.mcp.client.fixture.ASKING_FORM
import com.davils.kapi.mcp.client.fixture.ASKING_LINK
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.CANCEL
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST_PROMPTS
import com.davils.kapi.mcp.client.fixture.PAGE
import com.davils.kapi.mcp.client.fixture.READ
import com.davils.kapi.mcp.client.fixture.STATE
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.TaskSite
import com.davils.kapi.mcp.client.fixture.accepting
import com.davils.kapi.mcp.client.fixture.answers
import com.davils.kapi.mcp.client.fixture.asking
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.textIn
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.approval.ApprovalPolicy
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration.Companion.milliseconds

private val said: Map<String, InputAnswer> =
    mapOf("a" to InputAnswer.Accepted(objectOf("""{"name":"Ada"}""")), "b" to InputAnswer.Accepted())

private const val ANSWERED: String =
    """{"a":{"action":"accept","content":{"name":"Ada"}},"b":{"action":"accept"}}"""

private const val BOTH: String = "$ASKING_FORM,$ASKING_LINK"

private fun ConnectionSettingsBuilder.passOn() {
    answers { isPassingOn = true }
    tasks { minPollInterval = 1.milliseconds }
}

private fun siteOf(question: String): Site = Site.modern {
    on(DISCOVER) { asked -> asked.result(discovered("""{"tools":{}}""")) }
    on(CALL) { asked ->
        asked.result(
            question.takeIf { asked.answers() == null && textIn(asked.params, STATE) == null } ?: DONE,
        )
    }
}

private fun ToolReply.asked(): InputRequired = shouldBeInstanceOf<InputRequired>()

private fun contextOf(asked: InputRequired): CallContext = callContext {
    answers = said
    state = asked.state
}

class PassageTest : FunSpec({
    test("a question goes on to whoever made the call, and the call goes on with the answer") {
        val site = siteOf(asking(questions = BOTH, state = "s"))
        site.connected({ passOn() }) { connection ->
            val reply = connection.call(ECHO).value()
            val asked = reply.asked()
            asked.requests.map { request -> (request as InputRequest.Personal).message } shouldBe listOf(
                "notes: Who?",
                "notes: Visit",
            )
            asked.requests.last() shouldBe InputRequest.Link(key = "b", message = "notes: Visit", url = PAGE)
            connection.call(ECHO, context = contextOf(asked)).value() shouldBe ToolResult.text("done")
        }
        val last = site.last(CALL)
        last.answers() shouldBe objectOf(ANSWERED)
        textIn(last.params, STATE) shouldBe "s"
    }

    test("a question goes on through a catalog") {
        val site = siteOf(asking(questions = BOTH, state = "s"))
        site.connected({ passOn() }) { connection ->
            val catalog = catalog(SchemaCompiler { Outcome.Success(SchemaCheck { emptyList() }) }) {
                approvalPolicy = ApprovalPolicy.NEVER
            }
            catalog.add(connection.contribution("far").value()).value()
            val first = catalog.call(name = "far_$ECHO", arguments = objectOf("{}"), context = CallContext.EMPTY)
            val asked = first.shouldBeInstanceOf<CallOutcome.Answered<ToolReply>>().reply.asked()
            val context = callContext {
                answers = said
                state = asked.state
                onProgress { _, _, _ -> }
            }
            val second = catalog.call(name = "far_$ECHO", arguments = objectOf("{}"), context = context)
            second shouldBe CallOutcome.Answered(ToolResult.text("done"))
        }
        site.last(CALL).answers() shouldBe objectOf(ANSWERED)
    }

    test("the question of a task goes on, and the task with its answer") {
        val result = ""","result":{"content":[{"type":"text","text":"late"}]}"""
        val asking = TaskSite.asked(BOTH)
        val ended = TaskSite.noted(status = "completed", more = result)
        val tasks = TaskSite(first = asking, notes = arrayOf(asking, ended))
        tasks.site.connected({ passOn() }) { connection ->
            val reply = connection.call(ECHO).value()
            val asked = reply.asked()
            tasks.site.count(CANCEL) shouldBe 0
            connection.call(ECHO, context = contextOf(asked)).value() shouldBe ToolResult.text("late")
        }
        tasks.updates shouldBe listOf(objectOf(ANSWERED))
        tasks.site.count(CALL) shouldBe 1
    }

    test("a resource and a prompt may need an answer as well") {
        val site = Site.modern {
            listOf(READ, "prompts/get").forEach { method ->
                on(method) { asked -> asked.result(asking(questions = ASKING_FORM, state = "s")) }
            }
            on(LIST_PROMPTS) { asked ->
                asked.result("""{"resultType":"complete","prompts":[{"name":"a"}],"ttlMs":0,"cacheScope":"private"}""")
            }
        }
        site.connected({ passOn() }) { connection ->
            val replies = List(2) { connection.read("note://a").value() } + connection.render("a").value()
            replies.map { reply -> reply is InputRequired } shouldBe listOf(true, true, true)
        }
        site.count(READ) shouldBe 2
    }

    test("what no person can answer does not go on") {
        val mixed = asking("""$ASKING_FORM,"r":{"method":"roots/list"}""")
        siteOf(mixed).connected({ passOn() }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Unsupported
        }
        val unreadable = asking(""""a":{"method":"elicitation/create"}""")
        siteOf(unreadable).connected({ passOn() }) { connection ->
            connection.call(ECHO).failure() shouldBe
                RemoteFailure.Malformed("The server asks something that cannot be shown")
        }
    }

    test("a task whose question cannot be shown is cancelled") {
        val tasks = TaskSite(first = TaskSite.asked(""""a":{"method":"elicitation/create"}"""))
        tasks.site.connected({ passOn() }) { connection ->
            connection.call(ECHO).failure()::class shouldBe RemoteFailure.Malformed::class
        }
        tasks.site.count(CANCEL) shouldBe 1
    }

    test("a server that wants its state back gets it without a question to anybody") {
        val site = siteOf(asking(questions = "", state = "s"))
        site.connected({ passOn() }) { connection -> connection.call(ECHO).value() shouldBe ToolResult.text("done") }
        val context = callContext { state = objectOf("""{"state":"t"}""") }
        site.connected({ passOn() }) { connection -> connection.call(ECHO, context = context).value() }
        textIn(site.last(CALL).params, STATE) shouldBe "t"
    }

    test("an answer no server may ask for on this way does not go on") {
        val site = siteOf(asking(questions = ASKING_FORM, state = "s"))
        site.connected({ passOn() }) { connection ->
            val reply = connection.call(ECHO).value()
            val asked = reply.asked()
            val context = callContext {
                answers = said + ("r" to InputAnswer.Roots(emptyList()))
                state = asked.state
            }
            connection.call(ECHO, context = context).value() shouldBe ToolResult.text("done")
        }
        site.last(CALL).answers()?.keys shouldBe setOf("a", "b")
    }

    test("a connection that passes nothing on ignores what a call brings along") {
        val site = siteOf(asking(questions = ASKING_FORM, state = "s"))
        site.connected({ answers { forms = accepting } }) { connection ->
            val context = callContext {
                answers = said
                state = objectOf("""{"state":"foreign"}""")
            }
            connection.call(ECHO, context = context).value() shouldBe ToolResult.text("done")
        }
        val first = site.asked.first { asked -> asked.method == CALL }
        first.answers() shouldBe null
    }
})
