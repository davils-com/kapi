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

import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.LIST_PROMPTS
import com.davils.kapi.mcp.client.fixture.READ
import com.davils.kapi.mcp.client.fixture.READING
import com.davils.kapi.mcp.client.fixture.Routes
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.toolOf
import com.davils.kapi.mcp.client.fixture.toolsOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.tool
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonObject

private const val NAMESPACE: String = "n"

private const val REMOTE_ECHO: String = "n_echo"

private const val REVIEW: String = "review"

private const val COMPLETE: String = "completion/complete"

private const val RENDER: String = "prompts/get"

private const val REMOTE_REVIEW: String = "n_review"

private const val ANSWERED: String = "Answered"

private const val DETAIL: String = "a detail nobody may see"

private const val MESSAGE: String = """{"role":"user","content":{"type":"text","text":"Review."}}"""

private val arguments: JsonObject = JsonObject(emptyMap())

private fun everything(more: Routes.() -> Unit = {}): Site = Site.modern {
    on(LIST) { asked -> asked.result(toolsOf(toolOf(more = READING))) }
    on(LIST_PROMPTS) { asked -> asked.result("""{"prompts":[{"name":"$REVIEW","arguments":[{"name":"code"}]}]}""") }
    on("resources/list") { asked -> asked.result("""{"resources":[{"uri":"a:1","name":"a"}]}""") }
    on("resources/templates/list") { asked ->
        asked.result("""{"resourceTemplates":[{"uriTemplate":"b:{id}","name":"b"}]}""")
    }
    on(READ) { asked -> asked.result("""{"contents":[{"uri":${asked.params["uri"]},"text":"found"}]}""") }
    on(RENDER) { asked -> asked.result("""{"messages":[$MESSAGE]}""") }
    on(COMPLETE) { asked -> asked.result("""{"completion":{"values":["k"]}}""") }
    more()
}

private suspend fun Site.offered(isBelieved: Boolean = true, block: suspend (Catalog) -> Unit) {
    connected({ isTrusted = isBelieved }) { connection ->
        val contribution = connection.contribution(NAMESPACE) {
            tool("own") { handle { ToolResult.text("own") } }
        }
        val catalog = catalog(SchemaCompiler { Outcome.Success(SchemaCheck { emptyList() }) }) {
            approvalGate = { ApprovalDecision.Rejected("nobody is there") }
        }
        catalog.add(contribution.value()) shouldBe Outcome.Success(Unit)
        block(catalog)
    }
}

class ContributionTest : FunSpec({
    test("what a server offers stands in the catalog of the application") {
        everything().offered { catalog ->
            catalog.call(REMOTE_ECHO, arguments) shouldBe CallOutcome.Answered(ToolResult.text("done"))
            catalog.read("a:1").toString() shouldContain ANSWERED
            catalog.read("b:7").toString() shouldContain ANSWERED
            catalog.render(REMOTE_REVIEW, mapOf("code" to "x")).toString() shouldContain ANSWERED
            listOf(CompletionTarget.Prompt(REMOTE_REVIEW) to "code", CompletionTarget.Template("b:{id}") to "id")
                .forEach { [target, name] ->
                    val query = CompletionQuery(target = target, argument = name, value = "k")
                    catalog.complete(query).toString() shouldContain ANSWERED
                }
        }
    }

    test("a call through the catalog counts as a step deeper") {
        val site = everything()
        site.offered { catalog -> catalog.call(REMOTE_ECHO, arguments) }
        site.last(CALL).params.toString() shouldContain """"com.davils.kapi/depth":1"""
    }

    test("the hints of a server count only if it is trusted") {
        val site = everything()
        site.offered(isBelieved = false) { catalog ->
            val outcome = catalog.call(REMOTE_ECHO, arguments)
            outcome.toString() shouldContain "Refused"
        }
        site.count(CALL) shouldBe 0
    }

    test("a model learns why a server gave no answer, and no detail") {
        val answers = mapOf<Served, String>(
            Served(status = 500, body = DETAIL) to "notes answered with the status 500.",
            Served(status = 401) to "notes needs a login.",
            Served(status = 403) to "notes does not allow this.",
            Served(body = DETAIL) to "notes gave an answer that cannot be read.",
        )
        answers.forEach { [served, text] ->
            everything { on(CALL) { served } }.offered { catalog ->
                catalog.call(REMOTE_ECHO, arguments) shouldBe CallOutcome.Answered(ToolResult.failure(text))
            }
        }
    }

    test("a resource, a prompt or a suggestion that does not come is a failure of the call") {
        val site = everything {
            listOf(READ, RENDER, COMPLETE).forEach { method -> on(method) { Served(status = 500) } }
        }
        site.offered { catalog ->
            val failed = CallOutcome.Failed("RemoteFailureException")
            val query = CompletionQuery(target = CompletionTarget.Prompt(REMOTE_REVIEW), argument = "code", value = "k")
            catalog.read("a:1") shouldBe failed
            catalog.render(REMOTE_REVIEW, emptyMap()) shouldBe failed
            catalog.complete(query) shouldBe failed
        }
    }

    test("a server without suggestions is not asked for any") {
        val site = everything {
            on("server/discover") { asked ->
                val capabilities = """{"prompts":{},"tools":{}}"""
                asked.result(discovered(capabilities))
            }
        }
        site.offered { catalog ->
            val query = CompletionQuery(target = CompletionTarget.Prompt(REMOTE_REVIEW), argument = "code", value = "k")
            catalog.complete(query)
        }
        site.count(COMPLETE) shouldBe 0
    }

    test("there is no contribution of a server that does not answer") {
        listOf(LIST, LIST_PROMPTS, "resources/list", "resources/templates/list", "server/discover").forEach { method ->
            everything { on(method) { Served(status = 500) } }.connected { connection ->
                connection.contribution(NAMESPACE).failure() shouldBe RemoteFailure.Rejected(status = 500)
            }
        }
    }

    test("the tools of a server also work outside of a catalog") {
        val local = tool("local") { handle { ToolResult.text(DONE) } }
        everything().connected { connection ->
            val tools = connection.tools().value() + local
            tools.map { tool -> tool.definition.name } shouldBe listOf(ECHO, "local")
        }
    }
})
