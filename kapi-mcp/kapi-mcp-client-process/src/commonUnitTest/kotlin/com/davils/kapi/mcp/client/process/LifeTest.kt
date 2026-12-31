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

package com.davils.kapi.mcp.client.process

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.process.fixture.Heard
import com.davils.kapi.mcp.client.process.fixture.NAME
import com.davils.kapi.mcp.client.process.fixture.Patient
import com.davils.kapi.mcp.client.process.fixture.launcherOf
import com.davils.kapi.mcp.client.process.fixture.lined
import com.davils.kapi.mcp.client.process.fixture.program
import com.davils.kapi.mcp.client.process.fixture.readAll
import com.davils.kapi.mcp.client.process.fixture.scoped
import com.davils.knot.process.StartFailure
import com.davils.knot.testing.ScriptedLauncher
import com.davils.knot.testing.TestProcessResults
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

private const val STARTS: Int = 3

class LifeTest : FunSpec({
    test("a program exits by itself once its input is closed") {
        val left = CompletableDeferred<Boolean>()
        val launcher = launcherOf {
            readAll()
            left.complete(true)
            0
        }
        lined(launcher) { line ->
            val heard = Heard()
            line.open(heard).shouldBeNull()
            line.close()

            left.await() shouldBe true
            heard.end() shouldBe 1
            line.close()
            line.send("{}").shouldBeInstanceOf<RemoteFailure.Unreachable>().reason shouldBe "The program is not running"
        }
    }

    test("a program that does not is ended after its grace") {
        val launcher = launcherOf { awaitCancellation() }
        lined(launcher, configure = { exitGrace = 10.milliseconds }) { line ->
            val heard = Heard()
            line.open(heard).shouldBeNull()
            line.close()

            heard.end() shouldBe 1
        }
    }

    test("a program that ended is started again, but not again and again") {
        val time = TestTimeSource()
        val launcher = launcherOf { 1 }
        val configure: ProcessLineSettingsBuilder.() -> Unit = {
            maxStarts = STARTS
            timeSource = time
        }
        lined(launcher, configure = configure) { line ->
            repeat(STARTS) {
                val heard = Heard()
                line.open(heard).shouldBeNull()
                heard.end() shouldBe 1
            }
            line.open(Heard()).shouldBeInstanceOf<RemoteFailure.Unreachable>().reason shouldBe
                "The program was started too often"
            launcher.commands shouldHaveSize STARTS

            time += 1.minutes
            line.open(Heard()).shouldBeNull()
        }
    }

    test("opening an open line ends the program before it starts another") {
        val launcher = launcherOf {
            readAll()
            0
        }
        lined(launcher) { line ->
            val first = Heard()
            line.open(first).shouldBeNull()
            line.open(Heard()).shouldBeNull()

            first.end() shouldBe 1
            launcher.commands shouldHaveSize 2
        }
    }

    test("cancelling the scope ends the program") {
        val launcher = launcherOf {
            readAll()
            0
        }
        scoped { scope ->
            val heard = Heard()
            val line = processLine(launcher = launcher, scope = scope, program = program)
            line.open(heard).shouldBeNull()

            scope.cancel()

            heard.end() shouldBe 1
            val late = Heard()
            line.open(late).shouldBeNull()
            late.end() shouldBe 1
        }
    }

    test("a program that cannot start says why") {
        val reasons = mutableListOf<String>()
        StartFailure.entries.forEach { failure ->
            lined(ScriptedLauncher(fallback = TestProcessResults.notStarted(failure))) { line ->
                reasons += line.open(Heard()).shouldBeInstanceOf<RemoteFailure.Unreachable>().reason
            }
        }
        reasons shouldHaveSize StartFailure.entries.size
        reasons.shouldBeUnique()
    }

    test("a program nobody can wait for was not started") {
        lined(Patient { error("gone") }) { line ->
            line.open(Heard()).shouldBeInstanceOf<RemoteFailure.Unreachable>().reason shouldBe
                "The program could not be started"
        }
    }

    test("a program that ended right away counts as started") {
        val launcher = ScriptedLauncher()
        launcher.on(NAME, result = TestProcessResults.exited(exitCode = 1))
        lined(launcher) { line ->
            val heard = Heard()
            line.open(heard).shouldBeNull()
            heard.end() shouldBe 1
        }
    }
})
