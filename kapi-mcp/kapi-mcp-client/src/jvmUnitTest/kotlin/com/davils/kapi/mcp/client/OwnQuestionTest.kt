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

import com.davils.kapi.mcp.client.fixture.ASK
import com.davils.kapi.mcp.client.fixture.LATE
import com.davils.kapi.mcp.client.fixture.SPACE
import com.davils.kapi.mcp.client.fixture.accepting
import com.davils.kapi.mcp.client.fixture.inquiries
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.patient
import com.davils.kapi.mcp.client.fixture.piped
import com.davils.kapi.mcp.client.fixture.said
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.fixture.visited
import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.mcp.server.line.lineServer
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val GREETING: String = "Hello Ada"

private const val NOTHING: String = "{}"

private fun offered(contribution: Contribution = inquiries()): Catalog {
    val catalog = catalog(jsonSchemas())
    catalog.add(contribution) shouldBe Outcome.Success(Unit)
    return catalog
}

private fun ConnectionSettingsBuilder.answer(mode: ConnectionMode) {
    this.mode = mode
    answers { forms = accepting }
}

class OwnQuestionTest : FunSpec({
    val modes = listOf(ConnectionMode.Automatic, ConnectionMode.Handshake)

    test("a server of kapi asks a connection over HTTP, whichever version it speaks") {
        modes.forEach { mode ->
            visited(offered(), { answer(mode) }) { connection ->
                connection.said(tool = "${SPACE}_$ASK", arguments = NOTHING) shouldBe GREETING
            }
        }
    }

    test("a server of kapi asks a connection over a line, whichever version it speaks") {
        modes.forEach { mode ->
            piped(lineServer(offered(), patient)::serve, { answer(mode) }) { connection ->
                connection.said(tool = "${SPACE}_$ASK", arguments = NOTHING) shouldBe GREETING
            }
        }
    }

    test("a call a server of kapi goes on with as a task asks as well") {
        visited(offered(), { answer(ConnectionMode.Stateless) }, patient) { connection ->
            connection.said(tool = "${SPACE}_$LATE", arguments = NOTHING) shouldBe GREETING
        }
        piped(lineServer(offered(), patient)::serve, { answer(ConnectionMode.Stateless) }) { connection ->
            connection.said(tool = "${SPACE}_$LATE", arguments = NOTHING) shouldBe GREETING
        }
    }

    test("a question goes through a server in between to the one who asked") {
        val shown = mutableListOf<String>()
        val between: ConnectionSettingsBuilder.() -> Unit = {
            isTrusted = true
            answers { isPassingOn = true }
        }
        visited(offered(), between, patient) { near ->
            visited(offered(near.contribution("far").value()), {
                answers {
                    forms = QuestionHandler { question ->
                        shown += question.request.message
                        InputAnswer.Accepted(objectOf("""{"name":"Ada"}"""))
                    }
                }
            }) { connection ->
                listOf(ASK, LATE).forEach { tool ->
                    connection.said(tool = "far_${SPACE}_$tool", arguments = NOTHING) shouldBe GREETING
                }
            }
        }
        shown shouldBe List(2) { "notes: Who are you?" }
    }
})
