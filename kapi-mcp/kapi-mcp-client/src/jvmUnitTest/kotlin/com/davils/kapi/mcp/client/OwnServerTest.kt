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

import com.davils.kapi.mcp.client.fixture.DAY
import com.davils.kapi.mcp.client.fixture.LATEST
import com.davils.kapi.mcp.client.fixture.STATELESS
import com.davils.kapi.mcp.client.fixture.exercise
import com.davils.kapi.mcp.client.fixture.notes
import com.davils.kapi.mcp.client.fixture.piped
import com.davils.kapi.mcp.client.fixture.profile
import com.davils.kapi.mcp.client.fixture.said
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.fixture.visited
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.mcp.server.line.lineServer
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val FAR_ECHO: String = "far_t_echo"

private val modes: Map<ConnectionMode, String> =
    mapOf(ConnectionMode.Automatic to STATELESS, ConnectionMode.Handshake to LATEST)

private const val PRECISE: String = "12345678901234567890.10"

private fun offered(): Catalog {
    val catalog = catalog(jsonSchemas())
    catalog.add(notes()) shouldBe Outcome.Success(Unit)
    return catalog
}

class OwnServerTest : FunSpec({
    test("a connection reaches a server of kapi over HTTP, whichever version it speaks") {
        modes.forEach { [mode, version] ->
            visited(offered(), { this.mode = mode }) { connection ->
                exercise(connection = connection, version = version, number = PRECISE)
                val query = CompletionQuery(target = CompletionTarget.Template(DAY), argument = "day", value = "mon")
                connection.complete(query).value() shouldBe Completion(listOf("monday"))
            }
        }
    }

    test("a connection reaches a server of kapi over a line, whichever version it speaks") {
        modes.forEach { [mode, version] ->
            piped(lineServer(offered(), profile)::serve, { this.mode = mode }) { connection ->
                exercise(connection = connection, version = version, number = PRECISE)
            }
        }
    }

    test("what a server of kapi offers can be offered again, and is asked for as often as the depth allows") {
        visited(offered(), { isTrusted = true }) { connection ->
            val catalog = catalog(jsonSchemas())
            catalog.add(connection.contribution("far").value()) shouldBe Outcome.Success(Unit)
            visited(catalog, { isTrusted = true }) { further ->
                val text = """{"value":1.50}"""
                further.said(tool = FAR_ECHO, arguments = text) shouldBe text
                further.said(tool = FAR_ECHO, arguments = """{"value":[]}""") shouldContain "not valid"
            }
        }
    }
})
