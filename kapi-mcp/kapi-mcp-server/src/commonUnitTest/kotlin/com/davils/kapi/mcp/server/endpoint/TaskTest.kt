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
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.QuestionSettingsBuilder
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.TaskSettingsBuilder
import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.ASK
import com.davils.kapi.mcp.server.fixture.BAD_REQUEST
import com.davils.kapi.mcp.server.fixture.BOB
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.SAYING_ADA
import com.davils.kapi.mcp.server.fixture.Session
import com.davils.kapi.mcp.server.fixture.Session.Companion.heardIn
import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.TaskClient
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.WAIT
import com.davils.kapi.mcp.server.fixture.Waiting
import com.davils.kapi.mcp.server.fixture.asking
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.by
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.describing
import com.davils.kapi.mcp.server.fixture.linkOf
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.mounted
import com.davils.kapi.mcp.server.fixture.nameIn
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.sending
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.tokens
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.mcp.server.fixture.unanswered
import com.davils.kapi.mcp.server.fixture.within
import com.davils.kapi.mcp.server.serverProfile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

private const val KIND: String = "resultType"

private const val STATUS: String = "status"

private const val RESULT: String = "result"

private const val QUESTIONS: String = "inputRequests"

private const val WORKING: String = "working"

private const val ASKED: String = "input_required"

private const val WAITED: String = "waited"

private const val WHOLE: String = "complete"

private const val GET: String = "tasks/get"

private const val CANCEL: String = "tasks/cancel"

private const val COMPLETED: String = "completed"

private const val LATER: String = "s_later"

private const val PARAMS: String = "params"

private const val INCAPABLE: Int = -32_021

private const val METHOD_NOT_FOUND: Int = -32_601

private const val HOUR: String = "3600000"

private fun profileOf(
    questions: QuestionSettingsBuilder.() -> Unit = {},
    block: TaskSettingsBuilder.() -> Unit = { after = Duration.ZERO },
): ServerProfile = serverProfile(name = "notes", version = "1") {
    questions(questions)
    tasks(block)
}

private fun asksLater(waiting: Waiting): Contribution = contribution("s") {
    tool("later") {
        hints { isReadOnly = true }
        handle { call ->
            val _ = waiting.run()
            call.context.progress(1.0)
            nameIn(call.context)?.let { name -> ToolResult.text(name) } ?: unanswered
        }
    }
}

private fun listeningTo(id: String, own: JsonObject = TaskClient.holding): JsonObject {
    val params = """{"notifications":{"taskIds":["$id","none"]}}"""
    return stateless(method = "subscriptions/listen", params = params, own = own)
}

private suspend fun Visitor.listen(id: String, block: suspend (ByteReadChannel) -> Unit) {
    val message = listeningTo(id)
    val call = preparedPost {
        sending(message.toString())
        describing(message)
    }
    call.execute { response -> block(response.bodyAsChannel()) }
}

class TaskTest : FunSpec({
    context("a call that takes long") {
        test("becomes a task that has the result later") {
            val waiting = Waiting()
            serve(catalogOf(toolsOf(waiting)), profile = profileOf()) { client ->
                val tasks = TaskClient(client)
                val begun = tasks.call(WAIT)
                begun.text(KIND) shouldBe "task"
                begun.text(STATUS) shouldBe WORKING
                begun.text("ttlMs") shouldBe HOUR
                begun.text("pollIntervalMs") shouldBe "1000"

                val id = begun.text("taskId")
                val running = tasks.about(id).member(RESULT)
                running.text(KIND) shouldBe WHOLE
                running.text(STATUS) shouldBe WORKING
                waiting.released.complete(Unit)
                val done = tasks.awaited(id, COMPLETED)
                done.member(RESULT).toString() shouldContain WAITED
                done.text("createdAt") shouldBe begun.text("createdAt")
                val answered = tasks.answer(id = id, answers = "{}").member(RESULT)
                answered.keys shouldBe setOf(KIND, "_meta")
            }
        }

        test("is answered as ever when it is quick, or the client knows no tasks") {
            val waiting = Waiting()
            waiting.released.complete(Unit)
            serve(catalogOf(toolsOf(waiting)), profile = profileOf { after = 1.minutes }) { client ->
                val answer = TaskClient(client).call(WAIT)
                answer.text(KIND) shouldBe WHOLE
            }
            serve(catalogOf(toolsOf(waiting)), profile = profileOf()) { client ->
                val answer = TaskClient(client, asking).call(WAIT)
                answer.text(KIND) shouldBe WHOLE
                val session = Session.begin(client)
                val older = session.ask(method = "tools/call", params = """{"name":"$WAIT"}""")
                older.member(RESULT).toString() shouldContain WAITED
            }
        }

        test("is waited for when there is no place for it") {
            val waiting = Waiting()
            val catalog = catalogOf(toolsOf(waiting), asksLater(Waiting()))
            val narrow = profileOf {
                after = Duration.ZERO
                maxTasks = 1
            }
            serve(catalog, profile = narrow) { client ->
                val tasks = TaskClient(client)
                val held = tasks.begin(LATER)
                waiting.released.complete(Unit)
                tasks.call(WAIT).text(KIND) shouldBe WHOLE
                val _ = tasks.about(id = held, method = CANCEL)
            }
        }

        test("asks the user first, as long as it is no task") {
            serve(profile = profileOf { after = 1.minutes }) { client ->
                val answer = TaskClient(client).call(ASK)
                answer.text(KIND) shouldBe ASKED
            }
        }
    }

    context("a task") {
        test("asks the user and goes on with the answer") {
            val waiting = Waiting()
            val reporting = JsonObject(TaskClient.holding + objectOf("""{"progressToken":"p"}"""))
            serve(catalogOf(asksLater(waiting)), profile = profileOf()) { client ->
                val tasks = TaskClient(client, reporting)
                val id = tasks.begin(LATER)
                waiting.released.complete(Unit)
                val asked = tasks.awaited(id, ASKED)
                asked.member(QUESTIONS).keys shouldBe setOf("0:name")
                asked.within(QUESTIONS, "0:name", PARAMS).text("message") shouldBe "Which name?"

                tasks.answer(id = id, answers = """{"0:name":1}""").code() shouldBe INVALID_PARAMS
                tasks.answer(id = id, answers = """{"name":$SAYING_ADA}""").containsKey(RESULT) shouldBe true
                tasks.statusOf(id) shouldBe ASKED
                tasks.answer(id = id, answers = """{"0:name":$SAYING_ADA}""").containsKey(RESULT) shouldBe true
                val done = tasks.awaited(id, COMPLETED)
                done.containsKey(QUESTIONS) shouldBe false
                done.toString() shouldContain "Hello Ada, true"
            }
        }

        test("takes the answers one by one") {
            val waiting = Waiting()
            val several = contribution("s") {
                tool("later") {
                    hints { isReadOnly = true }
                    handle { call ->
                        val _ = waiting.run()
                        val answers = call.context.answers
                        InputRequired(listOf("a", "b").map(::linkOf)).takeIf { answers.isEmpty() }
                            ?: ToolResult.text(answers.toString())
                    }
                }
            }
            serve(catalogOf(several), profile = profileOf()) { client ->
                val tasks = TaskClient(client, TaskClient.visiting)
                val id = tasks.begin(LATER)
                waiting.released.complete(Unit)
                val _ = tasks.awaited(id, ASKED)
                val _ = tasks.answer(id = id, answers = """{"0:a":{"action":"accept"}}""")
                val left = tasks.about(id).member(RESULT)
                left.member(QUESTIONS).keys shouldBe setOf("0:b")
                val _ = tasks.answer(id = id, answers = """{"0:a":{"action":"cancel"},"0:b":{"action":"decline"}}""")
                val done = tasks.awaited(id, COMPLETED)
                done.toString() shouldContain "b=Declined"
                done.toString() shouldNotContain "Cancelled"
            }
        }

        test("ends when nobody can answer, or does") {
            suspend fun ended(profile: ServerProfile, own: JsonObject, status: String): JsonObject {
                val slow = Waiting()
                val ends = mutableListOf<JsonObject>()
                serve(catalogOf(asksLater(slow)), profile = profile) { client ->
                    val tasks = TaskClient(client, own)
                    val id = tasks.begin(LATER)
                    slow.released.complete(Unit)
                    ends += tasks.awaited(id, status)
                }
                return ends.single()
            }

            val lacking = ended(profile = profileOf(), own = TaskClient.silent, status = "failed")
            lacking.member("error").text("code") shouldBe INCAPABLE.toString()
            val hasty = profileOf(questions = { timeout = 20.milliseconds })
            val late = ended(profile = hasty, own = TaskClient.holding, status = COMPLETED)
            late.member(RESULT).text("isError") shouldBe "true"
            val mute = profileOf(questions = { maxRounds = 0 })
            val never = ended(profile = mute, own = TaskClient.holding, status = COMPLETED)
            never.member(RESULT).text("isError") shouldBe "true"
        }

        test("ends when the client cancels it, once") {
            val waiting = Waiting()
            serve(catalogOf(toolsOf(waiting)), profile = profileOf()) { client ->
                val tasks = TaskClient(client)
                val id = tasks.begin(WAIT)
                repeat(times = 2) {
                    tasks.about(id = id, method = CANCEL).containsKey(RESULT) shouldBe true
                }
                waiting.cancelled.await()
                val ended = tasks.about(id).member(RESULT)
                ended.text(STATUS) shouldBe "cancelled"
                ended.containsKey(RESULT) shouldBe false
            }
        }

        test("is gone after its time") {
            val waiting = Waiting()
            val short = profileOf {
                after = Duration.ZERO
                timeToLive = 50.milliseconds
            }
            serve(catalogOf(toolsOf(waiting)), profile = short) { client ->
                val tasks = TaskClient(client)
                val id = tasks.begin(WAIT)
                waiting.cancelled.await()
                while (tasks.about(id).containsKey(RESULT)) delay(5.milliseconds)
                tasks.about(id).code() shouldBe INVALID_PARAMS
            }
        }

        test("ends with its server") {
            val waiting = Waiting()
            val served = endpoint(catalogOf(toolsOf(waiting)), profileOf())
            mounted(served) { client ->
                val tasks = TaskClient(client)
                val id = tasks.begin(WAIT)
                served.close()
                waiting.cancelled.await()
                tasks.about(id).code() shouldBe INVALID_PARAMS
            }
        }

        test("belongs to its caller alone") {
            val waiting = Waiting()
            serve(
                catalog = catalogOf(toolsOf(waiting)),
                settings = { security(bearer()) },
                server = { authorizer(TOKENS, tokens) },
                profile = profileOf(),
            ) { client ->
                val ada = TaskClient(client) { by(ADA) }
                val bob = TaskClient(client) { by(BOB) }
                val id = ada.begin(WAIT)
                ada.about(id).containsKey(RESULT) shouldBe true
                bob.about(id).code() shouldBe INVALID_PARAMS
                bob.about(id = id, method = CANCEL).code() shouldBe INVALID_PARAMS
                ada.statusOf(id) shouldBe WORKING
            }
        }
    }

    context("a client") {
        test("hears how a task goes on") {
            val waiting = Waiting()
            serve(catalogOf(toolsOf(waiting)), profile = profileOf()) { client ->
                val id = TaskClient(client).begin(WAIT)
                client.listen(id) { lines ->
                    val agreed = heardIn(lines).within(PARAMS, "notifications")
                    agreed shouldBe objectOf("""{"taskIds":["$id"]}""")
                    val now = heardIn(lines)
                    now.text("method") shouldBe "notifications/tasks"
                    now.member(PARAMS).text(STATUS) shouldBe WORKING
                    waiting.released.complete(Unit)
                    val done = heardIn(lines).member(PARAMS)
                    done.text("taskId") shouldBe id
                    done.member(RESULT).toString() shouldContain WAITED
                    done.member("_meta")["io.modelcontextprotocol/subscriptionId"] shouldNotBe null
                }
            }
        }

        test("has to say that it knows tasks") {
            serve(profile = profileOf()) { client ->
                val params = """{"taskId":"none"}"""
                val response = client.ask(stateless(method = GET, params = params, own = asking))
                response.status.value shouldBe BAD_REQUEST
                val refused = TaskClient(client, asking).about("none")
                refused.within("error", "data") shouldBe objectOf(
                    """{"requiredCapabilities":{"extensions":{"io.modelcontextprotocol/tasks":{}}}}""",
                )
                client.answered(listeningTo(id = "none", own = asking)).code() shouldBe INCAPABLE
            }
        }

        test("names a task there is") {
            serve(profile = profileOf()) { client ->
                val tasks = TaskClient(client)
                tasks.about("none").code() shouldBe INVALID_PARAMS
                tasks.ask(method = GET, params = "{}").code() shouldBe INVALID_PARAMS
            }
        }

        test("learns whether a server has tasks") {
            val discovering = stateless("server/discover")
            serve(profile = profileOf()) { client ->
                val capabilities = client.result(discovering).member("capabilities")
                capabilities.member("extensions") shouldBe objectOf("""{"io.modelcontextprotocol/tasks":{}}""")
            }
            serve { client ->
                client.result(discovering).toString() shouldNotContain "extensions"
                val tasks = TaskClient(client)
                tasks.about("none").code() shouldBe METHOD_NOT_FOUND
                client.listen("none") { lines ->
                    heardIn(lines).within(PARAMS, "notifications") shouldBe JsonObject(emptyMap())
                }
            }
        }
    }
})
