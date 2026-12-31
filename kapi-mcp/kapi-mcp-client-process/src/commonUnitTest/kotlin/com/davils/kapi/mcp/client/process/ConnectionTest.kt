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

import com.davils.kapi.mcp.client.process.fixture.NAME
import com.davils.kapi.mcp.client.process.fixture.launcherOf
import com.davils.kapi.mcp.client.process.fixture.program
import com.davils.kapi.mcp.client.process.fixture.say
import com.davils.kapi.mcp.client.process.fixture.scoped
import com.davils.kapi.mcp.client.process.fixture.text
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration.Companion.minutes

private const val DISCOVERED: String =
    """{"resultType":"complete","supportedVersions":["2026-07-28"],"capabilities":{"tools":{}},"ttlMs":60000,""" +
        """"cacheScope":"private","_meta":{"io.modelcontextprotocol/serverInfo":{"name":"notes","version":"2"}}}"""

class ConnectionTest : FunSpec({
    test("a connection starts the program with its first question and ends it when it is closed") {
        val left = CompletableDeferred<Unit>()
        val launcher = launcherOf {
            input.collect { bytes ->
                val request = Json.parseToJsonElement(bytes.text())
                val id = request.jsonObject.getValue("id")
                say("""{"jsonrpc":"2.0","id":$id,"result":$DISCOVERED}""" + "\n")
            }
            left.complete(Unit)
            0
        }
        val server = remoteServer(NAME) { endpoint = program }
        scoped { scope ->
            val connection = connection(launcher = launcher, scope = scope, server = server) {
                probeTimeout = 1.minutes
                openTimeout = 1.minutes
            }
            launcher.commands.size shouldBe 0

            connection.open().shouldBeInstanceOf<Outcome.Success<*>>()
            connection.close()

            left.await()
            launcher.commands.size shouldBe 1
        }
    }
})
