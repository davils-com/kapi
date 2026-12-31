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
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.GET
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.TaskSite
import com.davils.kapi.mcp.client.fixture.TaskSite.Companion.asked
import com.davils.kapi.mcp.client.fixture.TaskSite.Companion.noted
import com.davils.kapi.mcp.client.fixture.UPDATE
import com.davils.kapi.mcp.client.fixture.WORKING
import com.davils.kapi.mcp.client.fixture.accepting
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

private const val COMPLETED: String = "completed"

private const val RESULT: String = ""","result":{"content":[{"type":"text","text":"late"}]}"""

private val finished: String = noted(status = COMPLETED, more = RESULT)

private val late: ToolResult = ToolResult.text("late")

private fun ConnectionSettingsBuilder.hurry(timeout: Duration? = null) {
    tasks {
        minPollInterval = 1.milliseconds
        timeout?.let { time -> this.timeout = time }
    }
}

private fun tracking(configure: TaskTrackingBuilder.() -> Unit): TaskTrackingBuilder.() -> Unit = configure

class TaskTrackingTest : FunSpec({
    test("a call that goes on as a task is followed to its result") {
        val tasks = TaskSite(notes = arrayOf(noted(WORKING), finished))
        tasks.site.connected({ hurry() }) { connection -> connection.call(ECHO).value() shouldBe late }
        tasks.site.methods().drop(1) shouldBe listOf(LIST, CALL, GET, GET)
        val asked = tasks.site.last(GET)
        asked.params["taskId"] shouldBe JsonPrimitive("t-1")
        asked.header("Mcp-Name") shouldBe "t-1"
        asked.header("Mcp-Method") shouldBe GET
    }

    test("a server need not say how often to ask") {
        val short = noted(WORKING).replace(oldValue = ""","pollIntervalMs":0""", newValue = "")
        val tasks = TaskSite(first = short, notes = arrayOf(finished))
        tasks.site.connected({ tasks { pollInterval = 1.milliseconds } }) { connection ->
            connection.call(ECHO).value() shouldBe late
        }
    }

    test("a task may be over before anybody asked for it") {
        val tasks = TaskSite(first = finished)
        tasks.site.connected { connection -> connection.call(ECHO).value() shouldBe late }
        tasks.site.count(GET) shouldBe 0
    }

    test("a task asks the application, every question once") {
        val both = asked("$ASKING_FORM,$ASKING_LINK")
        val tasks = TaskSite(notes = arrayOf(asked(ASKING_FORM), both, finished))
        tasks.site.connected({
            hurry()
            answers {
                forms = accepting
                links = accepting
            }
        }) { connection -> connection.call(ECHO).value() shouldBe late }
        tasks.updates shouldBe listOf(
            objectOf("""{"a":{"action":"accept","content":{"name":"Ada"}}}"""),
            objectOf("""{"b":{"action":"accept"}}"""),
        )
        tasks.site.last(UPDATE).params["taskId"] shouldBe JsonPrimitive("t-1")
    }

    test("a task whose questions nobody answers, or that asks too often, is cancelled") {
        val silent = TaskSite(asked(ASKING_FORM))
        silent.site.connected({ hurry() }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Unsupported
        }
        silent.site.methods().last() shouldBe CANCEL

        val curious = TaskSite(asked(ASKING_FORM), asked(ASKING_LINK))
        curious.site.connected({
            hurry()
            answers {
                maxRounds = 1
                forms = accepting
                links = accepting
            }
        }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Malformed("The server asks too often")
        }
        curious.site.count(CANCEL) shouldBe 1
    }

    test("a task that failed, was given up or ended without a result is a failure") {
        val error = ""","error":{"code":-5,"message":"no","data":1}"""
        val refused = RemoteFailure.Refused(code = -5, message = "no", data = JsonPrimitive(1))
        val table = listOf(
            noted(status = "failed", more = error) to refused,
            noted("cancelled") to RemoteFailure.Cancelled,
            noted(COMPLETED) to RemoteFailure.Malformed("The task of the server ended without a result"),
        )
        table.forEach { [note, failure] ->
            val tasks = TaskSite(notes = arrayOf(note))
            tasks.site.connected({ hurry() }) { connection -> connection.call(ECHO).failure() shouldBe failure }
            tasks.site.count(CANCEL) shouldBe 0
        }
    }

    test("a task that cannot be read is a failure") {
        val table = listOf("""{"resultType":"complete","status":"working"}""", """{"taskId":"t-1"}""")
        table.forEach { note ->
            val tasks = TaskSite(notes = arrayOf(note))
            tasks.site.connected({ hurry() }) { connection ->
                connection.call(ECHO).failure()::class shouldBe RemoteFailure.Malformed::class
            }
        }
    }

    test("a task that takes too long is cancelled") {
        val tasks = TaskSite()
        tasks.site.connected({ hurry(timeout = 30.milliseconds) }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.TimedOut
        }
        tasks.site.count(CANCEL) shouldBe 1
    }

    test("a task nobody waits for any more is cancelled") {
        val tasks = TaskSite()
        tasks.site.connected({ hurry() }) { connection ->
            coroutineScope {
                val call = launch(start = CoroutineStart.UNDISPATCHED) {
                    val _ = connection.call(ECHO)
                }
                tasks.polled.await()
                call.cancelAndJoin()
            }
        }
        tasks.site.methods().last() shouldBe CANCEL
    }

    test("a connection may do without tasks") {
        val tasks = TaskSite()
        tasks.site.connected({ tasks { isEnabled = false } }) { connection ->
            connection.call(ECHO).failure()::class shouldBe RemoteFailure.Malformed::class
        }
        tasks.site.count(GET) shouldBe 0
    }

    test("the tracking of tasks keeps its bounds") {
        val table = mapOf<TaskTrackingBuilder.() -> Unit, String>(
            tracking { timeout = Duration.ZERO } to "tasks.timeout",
            tracking { timeout = 31.days } to "tasks.timeout",
            tracking { pollInterval = Duration.ZERO } to "tasks.pollInterval",
            tracking { minPollInterval = Duration.ZERO } to "tasks.minPollInterval",
            tracking { maxPollInterval = 1.milliseconds } to "tasks.maxPollInterval",
        )
        table.forEach { [configure, problem] ->
            val failure = shouldThrow<ValidationException> {
                TaskSite().site.connected({ tasks(configure) }) { }
            }
            failure.message shouldContain problem.substringAfter('.')
        }
        val tracking = TaskTrackingBuilder().build()
        tracking.toString() shouldBe "TaskTracking(isEnabled=true, timeout=1h)"
    }
})
