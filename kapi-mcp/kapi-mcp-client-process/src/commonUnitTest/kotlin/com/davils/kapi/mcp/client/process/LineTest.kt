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
import com.davils.kapi.mcp.client.process.fixture.echo
import com.davils.kapi.mcp.client.process.fixture.launcherOf
import com.davils.kapi.mcp.client.process.fixture.lined
import com.davils.kapi.mcp.client.process.fixture.readAll
import com.davils.kapi.mcp.client.process.fixture.say
import com.davils.knot.process.ProcessLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.ByteString

private const val FIRST: String = """{"id":1}"""

private const val LARGE: Int = 32

private const val INVALID: Byte = -1

private const val BREAK: Byte = 10

class LineTest : FunSpec({
    test("a message goes to the program and its answer comes back") {
        val launcher = launcherOf {
            echo()
            0
        }
        lined(launcher) { line ->
            val heard = Heard()
            line.send("{}").shouldBeInstanceOf<RemoteFailure.Unreachable>()
            line.open(heard).shouldBeNull()

            line.send(FIRST).shouldBeNull()
            line.send("""{"id":"Köln"}""").shouldBeNull()

            heard.messages(2) shouldBe listOf(FIRST, """{"id":"Köln"}""")
        }
    }

    test("a message a program cannot take is not sent") {
        val launcher = launcherOf {
            echo()
            0
        }
        lined(launcher) { line ->
            line.open(Heard()).shouldBeNull()
            val failure = line.send("x".repeat(ProcessLimits.MAX_INPUT_BYTES))
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>().reason shouldBe
                "The message is too large for a program"
            line.send(FIRST).shouldBeNull()
        }
    }

    test("messages are cut at line breaks, wherever the pieces end") {
        val launcher = launcherOf {
            say("""{"id":""")
            say("1}\r\n")
            say("\n  \n")
            say("""{"id":2}""")
            say("\n{")
            write(ByteString(INVALID, BREAK))
            say(":0}\n")
            say("""{"id":4}""")
            0
        }
        lined(launcher) { line ->
            val heard = Heard()
            line.open(heard).shouldBeNull()

            heard.end() shouldBe 1
            heard.messages(1) shouldBe listOf(FIRST, """{"id":2}""", ":0}", """{"id":4}""")
        }
    }

    test("a program that sends too large a message is ended") {
        val launcher = launcherOf {
            say("{}\n")
            say("x".repeat(LARGE) + "\n")
            say("{}\n" + "x".repeat(LARGE + 1))
            readAll()
            0
        }
        lined(launcher, configure = { maxMessageBytes = LARGE }) { line ->
            val heard = Heard()
            line.open(heard).shouldBeNull()

            heard.end() shouldBe 1
            heard.messages(1) shouldBe listOf("{}", "x".repeat(LARGE), "{}")
            line.send("{}").shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
    }

    test("a receiver that fails ends the program") {
        val launcher = launcherOf {
            say("{}\n{}\n")
            readAll()
            0
        }
        lined(launcher) { line ->
            val heard = Heard(isBroken = true)
            line.open(heard).shouldBeNull()

            heard.end() shouldBe 1
            heard.messages(1) shouldBe listOf("{}")
        }
    }
})
