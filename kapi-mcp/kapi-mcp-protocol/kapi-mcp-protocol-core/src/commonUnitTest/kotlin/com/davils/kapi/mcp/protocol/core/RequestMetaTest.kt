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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.core

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.problem
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonPrimitive

private const val TOKEN: Int = 7

private const val LONGEST: Int = 256

private const val LONG: Int = LONGEST + 1

private fun metaOf(members: String): RequestMeta = RequestMeta.of(objectOf("""{"_meta":{$members}}""")).value()

private fun problemOf(name: String, value: String): String =
    RequestMeta.of(objectOf("""{"_meta":{"$name":$value}}""")).problem()

class RequestMetaTest : FunSpec({
    test("a request says what it speaks, for whom and what is asked of the server") {
        val meta = metaOf(
            """"io.modelcontextprotocol/protocolVersion":"2026-07-28",""" +
                """"io.modelcontextprotocol/clientInfo":{"name":"c","version":"1","title":"C"},""" +
                """"io.modelcontextprotocol/clientCapabilities":{"elicitation":{}},""" +
                """"progressToken":7,"traceparent":"00","io.modelcontextprotocol/other":1""",
        )
        meta.version shouldBe "2026-07-28"
        meta.client shouldBe Party(name = "c", version = "1", title = "C")
        meta.capabilities shouldBe objectOf("""{"elicitation":{}}""")
        meta.progressToken shouldBe JsonPrimitive(TOKEN)
        meta.metadata shouldBe objectOf("""{"traceparent":"00"}""")
        meta.toString() shouldBe "RequestMeta(version=2026-07-28)"
    }

    test("a request may say what it wants to hear") {
        val name = "io.modelcontextprotocol/logLevel"
        metaOf(""""$name":"warning"""").logLevel shouldBe LogLevel.Warning
        metaOf("").logLevel shouldBe null
        listOf(""""loud"""", "1").forEach { level -> problemOf(name = name, value = level) shouldContain "logLevel" }
    }

    test("a request may say nothing") {
        val meta = RequestMeta.of(objectOf("{}")).value()
        listOf(meta.version, meta.client, meta.capabilities, meta.progressToken) shouldBe listOf(null, null, null, null)
        meta.toString() shouldBe "RequestMeta(version=none)"
    }

    test("what a request says has a form") {
        RequestMeta.of(objectOf("""{"_meta":1}""")).problem() shouldContain "_meta"
        problemOf(name = "io.modelcontextprotocol/protocolVersion", value = "1") shouldContain "protocolVersion"
        problemOf(name = "io.modelcontextprotocol/clientCapabilities", value = "[]") shouldContain "clientCapabilities"
        listOf("true", "1.5", "null", "{}").forEach { token ->
            problemOf(name = "progressToken", value = token) shouldContain "progressToken"
        }
        val long = "a".repeat(LONG)
        val broken = listOf(
            "1",
            "{}",
            """{"name":"a"}""",
            """{"version":"1"}""",
            """{"name":"$long","version":"1"}""",
            """{"name":"a","version":"$long"}""",
        )
        broken.forEach { client ->
            problemOf(name = "io.modelcontextprotocol/clientInfo", value = client) shouldContain "clientInfo"
        }
    }

    test("a title that is too long is left out") {
        val client = """{"name":"a","version":"1","title":"${"t".repeat(LONG)}"}"""
        metaOf(""""io.modelcontextprotocol/clientInfo":$client""").client shouldBe Party(name = "a", version = "1")
    }

    test("a request says how deep it is, and nonsense counts as the start") {
        val deepest = ContributionLimits.MAX_CALL_DEPTH + 1
        val expected = mapOf("2" to 2, "-1" to 0, "\"2\"" to 0, "{}" to 0, "1.5" to 0, "99999999999" to deepest)
        expected.forEach { [value, depth] ->
            val meta = metaOf(""""com.davils.kapi/depth":$value""")
            meta.depth shouldBe depth
            meta.metadata shouldBe objectOf("{}")
        }
        RequestMeta.of(objectOf("{}")).value().depth shouldBe 0
    }

    test("the versions are listed from the newest on") {
        ProtocolVersions.all shouldBe ProtocolVersions.all.sortedDescending()
    }
})
