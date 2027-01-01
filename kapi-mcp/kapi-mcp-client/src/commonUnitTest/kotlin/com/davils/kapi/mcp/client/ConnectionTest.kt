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

import com.davils.kapi.mcp.client.fixture.ADDRESS
import com.davils.kapi.mcp.client.fixture.Asked
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.LIST_PROMPTS
import com.davils.kapi.mcp.client.fixture.METHOD_FIELD
import com.davils.kapi.mcp.client.fixture.MINUTE
import com.davils.kapi.mcp.client.fixture.READ
import com.davils.kapi.mcp.client.fixture.STATELESS
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.VERSION_FIELD
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.promptNames
import com.davils.kapi.mcp.client.fixture.textIn
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.internal.JsonLengths
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val README: String = "file:///readme"

private const val REVIEW: String = "review"

private const val COMPLETE: String = "completion/complete"

private const val LANGUAGE: String = "language"

private val READS: List<String> = listOf("a:1", "a:2", "a:2", "a:1", "a:2")

private const val KEY: String = "vault/key"

private const val KEY_FIELD: String = "X-Key"

private const val TEXT: String = "text"

private const val CODE_ARGUMENT: String = """{"code":"x"}"""

private const val CONTENTS: String =
    """{"resultType":"complete","contents":[{"uri":"$README","text":"$TEXT"}],"ttlMs":$MINUTE}"""

private fun readmeOf(asked: Asked): Served = asked.result(CONTENTS)

class ConnectionTest : FunSpec({
    test("a server introduces itself without a handshake") {
        val site = Site.modern()
        site.connected({ clientName = "probe" }) { connection ->
            val details = connection.open().value()
            details.protocolVersion shouldBe STATELESS
            listOf(details.name, details.title, details.version) shouldBe listOf("notes", "Notes", "2")
            details.instructions shouldBe "Be brief."
            DefinitionKind.entries.filter(details::offers) shouldBe DefinitionKind.entries
            details.toString() shouldContain STATELESS
            connection.open().value() shouldBe details
            connection.toString() shouldContain "notes"
        }
        val asked = site.asked.single()
        asked.url shouldBe ADDRESS
        asked.header(VERSION_FIELD) shouldBe STATELESS
        asked.header(METHOD_FIELD) shouldBe DISCOVER
        asked.header("Accept") shouldBe "application/json, text/event-stream"
        asked.params.toString() shouldContain """"name":"probe""""
    }

    test("a tool is called with everything the server wants to know") {
        val site = Site.modern()
        val context = callContext { depth = 2 }
        site.connected { connection ->
            val arguments = objectOf("""{"region":"Köln","text":"hi"}""")
            connection.call(ECHO, arguments, context).value() shouldBe ToolResult.text("done")
            connection.call(ECHO).value()
        }
        val [first, second] = site.asked.filter { asked -> asked.method == CALL }
        first.header(METHOD_FIELD) shouldBe CALL
        first.header("Mcp-Name") shouldBe ECHO
        first.header("Mcp-Param-Region") shouldBe "=?base64?S8O2bG4=?="
        first.params["arguments"] shouldBe objectOf("""{"region":"Köln","text":"hi"}""")
        first.params.toString() shouldContain """"com.davils.kapi/depth":2"""
        second.header("Mcp-Param-Region") shouldBe null
        second.params.toString() shouldNotContain "depth"
    }

    test("resources are read, kept and missed") {
        val time = TestTimeSource()
        val site = Site.modern {
            on(READ) { asked ->
                val isKnown = textIn(asked.params, "uri") == README
                readmeOf(asked).takeIf { isKnown } ?: asked.refusal(code = -32_602, status = 400)
            }
        }
        site.connected({ timeSource = time }) { connection ->
            val contents = ResourceContents.Text(uri = README, text = TEXT)
            repeat(2) { connection.read(README).value() shouldBe ResourceResult(listOf(contents)) }
            site.count(READ) shouldBe 1
            time += 61.seconds
            connection.read(README).value()
            site.count(READ) shouldBe 2
            connection.read("file:///other").value() shouldBe ResourceMissing
        }
        site.asked.first { asked -> asked.method == READ }.header("Mcp-Name") shouldBe README
    }

    test("only as many resources are kept as the limits allow") {
        val expected = mapOf(0 to READS.size, 1 to READS.size - 1, 2 to 2)
        expected.forEach { [limit, asked] ->
            val site = Site.modern { on(READ) { asked -> readmeOf(asked) } }
            site.connected({ limits { maxKeptResources = limit } }) { connection ->
                READS.forEach { uri -> connection.read(uri).value() }
            }
            site.count(READ) shouldBe asked
        }
    }

    test("only as much of the resources is kept as the limits allow") {
        val length = JsonLengths.of(objectOf(CONTENTS)).toInt()
        val expected = mapOf(0 to READS.size, length - 1 to READS.size, length to READS.size - 1, length * 2 to 2)
        expected.forEach { [limit, asked] ->
            val site = Site.modern { on(READ) { asked -> readmeOf(asked) } }
            site.connected({ limits { maxKeptLength = limit } }) { connection ->
                READS.forEach { uri -> connection.read(uri).value() }
            }
            site.count(READ) shouldBe asked
        }
    }

    test("resources and templates are listed") {
        val site = Site.modern {
            on("resources/list") { asked -> asked.result("""{"resources":[{"uri":"$README","name":"readme"}]}""") }
            on("resources/templates/list") { asked ->
                asked.result("""{"resourceTemplates":[{"uriTemplate":"file:///{path}","name":"file"}]}""")
            }
        }
        site.connected { connection ->
            val resources = connection.resources().value()
            val templates = connection.templates().value()
            resources.map { resource -> resource.definition.uri } shouldBe listOf(README)
            templates.map { template -> template.definition.name } shouldBe listOf("file")
        }
    }

    test("a prompt is rendered") {
        val message = """{"role":"user","content":{"type":"text","text":"Review."}}"""
        val site = Site.modern {
            on(LIST_PROMPTS) { asked -> asked.result("""{"prompts":[{"name":"$REVIEW"}]}""") }
            on("prompts/get") { asked -> asked.result("""{"messages":[$message]}""") }
        }
        site.connected { connection ->
            val expected = PromptResult(listOf(PromptMessage.user("Review.")))
            connection.promptNames() shouldBe listOf(REVIEW)
            connection.render(REVIEW, mapOf("code" to "x")).value() shouldBe expected
            connection.render("other").failure() shouldBe RemoteFailure.NotOffered("other")
        }
        site.last("prompts/get").params["arguments"] shouldBe objectOf(CODE_ARGUMENT)
    }

    test("an argument is completed") {
        val site = Site.modern {
            on(COMPLETE) { asked -> asked.result("""{"completion":{"values":["kotlin"],"total":1}}""") }
        }
        site.connected { connection ->
            val prompt = CompletionQuery(
                target = CompletionTarget.Prompt(REVIEW),
                argument = LANGUAGE,
                value = "ko",
                resolved = mapOf("code" to "x"),
            )
            val template = CompletionTarget.Template("a:{b}")
            connection.complete(prompt).value() shouldBe Completion(listOf("kotlin"), total = 1)
            site.last(COMPLETE).params - "_meta" shouldBe objectOf(
                """{"ref":{"type":"ref/prompt","name":"$REVIEW"},"argument":{"name":"$LANGUAGE","value":"ko"},""" +
                    """"context":{"arguments":$CODE_ARGUMENT}}""",
            )
            connection.complete(CompletionQuery(target = template, argument = "b", value = "k")).value()
            site.last(COMPLETE).params["ref"] shouldBe objectOf("""{"type":"ref/resource","uri":"a:{b}"}""")
        }
    }

    test("what a server does not have is not asked for") {
        val site = Site.modern { on(DISCOVER) { asked -> asked.result(discovered(capabilities = "{}")) } }
        site.connected { connection ->
            val details = connection.open().value()
            repeat(2) { connection.tools().value() shouldBe emptyList() }
            connection.call(ECHO).failure() shouldBe RemoteFailure.NotOffered(ECHO)
            details.offers(DefinitionKind.Tool) shouldBe false
        }
        site.methods() shouldBe listOf(DISCOVER)
    }

    test("the description of the server adds header fields, also secret ones") {
        val endpoint = RemoteEndpoint.Http(
            url = ADDRESS,
            headers = mapOf("X-Team" to "core"),
            secretHeaders = mapOf(KEY_FIELD to KEY),
        )
        val site = Site.modern(endpoint)
        site.connected({ secrets = SecretSource { name -> Secret("value of $name") } }) { connection ->
            connection.tools().value()
        }
        site.asked.map { asked -> asked.header("X-Team") }.toSet() shouldBe setOf("core")
        site.asked.map { asked -> asked.header(KEY_FIELD) }.toSet() shouldBe setOf("value of $KEY")
    }

    test("a secret that is missing keeps the request from being sent") {
        val site = Site.modern(RemoteEndpoint.Http(url = ADDRESS, secretHeaders = mapOf(KEY_FIELD to KEY)))
        listOf(SecretSource { null }, SecretSource { error("broken") }).forEach { source ->
            site.connected({ secrets = source }) { connection ->
                connection.open().failure() shouldBe RemoteFailure.SecretMissing(KEY)
            }
        }
        site.asked.shouldBeEmpty()
    }

    test("a header the server does not agree with is sent again from a new list") {
        val site = Site.modern {
            on(CALL) { asked ->
                val refused = asked.refusal(code = -32_020, status = 400)
                refused.takeIf { isFirst(asked) } ?: asked.result("""{"content":[]}""")
            }
        }
        site.connected { connection -> connection.call(ECHO).value() shouldBe ToolResult(emptyList()) }
        site.methods() shouldBe listOf(DISCOVER, LIST, CALL, LIST, CALL)
    }
})
