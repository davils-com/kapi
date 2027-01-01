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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.call.CallInterceptor
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.fixture.DELETE
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val DONE: String = "done"
private const val GUARD: String = "guard"

private val draining: CallOutcome<Nothing> = CallOutcome.Unavailable(Unavailability.Draining)
private val withdrawn: CallOutcome<Nothing> = CallOutcome.Unavailable(Unavailability.Withdrawn)
private val overloaded: CallOutcome<Nothing> = CallOutcome.Unavailable(Unavailability.Overloaded)

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogDepartureTest : FunSpec({
    test("drains by letting calls end and refusing new ones") {
        runTest {
            val release = CompletableDeferred<Unit>()
            val catalog = catalogOf(waitingFor(release))
            val running = async { catalog.call(READ, arguments()) }
            runCurrent()
            val drained = launch { catalog.drain(setOf(FILES, "unknown")) }
            runCurrent()

            drained.isActive shouldBe true
            catalog.call(READ, arguments()) shouldBe draining
            catalog.snapshot.tools.size shouldBe 2
            release.complete(Unit)
            running.await().text() shouldBe DONE
            drained.join()
            catalog.call(READ, arguments()) shouldBe draining
            catalog.resume(setOf(FILES))
            catalog.call(READ, arguments()).text() shouldBe DONE
        }
    }

    test("a drain ends when the contributions stay after all") {
        runTest {
            val release = CompletableDeferred<Unit>()
            val catalog = catalogOf(waitingFor(release))
            val running = async { catalog.call(READ, arguments()) }
            runCurrent()
            val drained = launch { catalog.drain(setOf(FILES)) }
            runCurrent()
            catalog.resume(setOf(FILES))
            runCurrent()

            drained.isCompleted shouldBe true
            release.complete(Unit)
            running.await().text() shouldBe DONE
        }
    }

    test("a removed contribution takes its running calls with it") {
        runTest {
            val ended = mutableListOf<String>()
            val catalog = catalogOf(
                files {
                    try {
                        awaitCancellation()
                    } finally {
                        ended += "handler"
                    }
                },
            )
            val running = async { catalog.call(READ, arguments()) }
            runCurrent()
            catalog.remove(setOf(FILES))

            running.await() shouldBe withdrawn
            ended shouldContainExactly listOf("handler")
            catalog.call(READ, arguments()) shouldBe CallOutcome.Unknown
        }
    }

    test("a removed contribution ends the calls that wait for an approval") {
        runTest {
            val catalog = catalogOf(files()) { approvalGate = ApprovalGate { awaitCancellation() } }
            val running = async { catalog.call(DELETE, arguments()) }
            runCurrent()
            catalog.remove(setOf(FILES))

            running.await() shouldBe withdrawn
        }
    }

    test("a removed contribution takes the calls its interceptor holds with it") {
        runTest {
            val guard = contribution(GUARD) { intercept(CallInterceptor { _, _ -> awaitCancellation() }) }
            val catalog = catalogOf(files(), guard) { interceptorReach = InterceptorReach.All }
            val running = async { catalog.call(READ, arguments()) }
            runCurrent()
            catalog.remove(setOf(GUARD))

            running.await() shouldBe withdrawn
            catalog.call(READ, arguments()).text() shouldBe DONE
        }
    }

    test("no call passes while an interceptor drains") {
        runTest {
            val guard = contribution(GUARD) { intercept(CallInterceptor { call, next -> next(call) }) }
            val catalog = catalogOf(files(), guard) { interceptorReach = InterceptorReach.All }
            catalog.drain(setOf(GUARD))

            catalog.call(READ, arguments()) shouldBe draining
        }
    }

    test("a caller that leaves cancels its handler and frees the place") {
        runTest {
            val release = CompletableDeferred<Unit>()
            val catalog = catalogOf(waitingFor(release)) { limits { maxConcurrentCalls = 1 } }
            val running = async { catalog.call(READ, arguments()) }
            runCurrent()

            catalog.call(READ, arguments()) shouldBe overloaded
            running.cancelAndJoin()
            release.complete(Unit)
            catalog.call(READ, arguments()).text() shouldBe DONE
        }
    }

    test("nobody takes the places of the others") {
        runTest {
            val release = CompletableDeferred<Unit>()
            val catalog = catalogOf(waitingFor(release)) { limits { maxConcurrentCallsPerPrincipal = 1 } }
            val [ada, bob] = listOf("ada", "bob").map { name -> callContext { caller = Caller(principal(name)) } }
            val running = listOf(ada, bob).map { context -> async { catalog.call(READ, arguments(), context) } }
            runCurrent()

            catalog.call(READ, arguments(), ada) shouldBe overloaded
            release.complete(Unit)
            running.map { call -> call.await().text() } shouldBe List(size = 2) { DONE }
            catalog.call(READ, arguments(), ada).text() shouldBe DONE
        }
    }
})

private fun waitingFor(release: Deferred<Unit>) = files {
    release.await()
    ToolResult.text(DONE)
}
