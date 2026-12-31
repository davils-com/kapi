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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.reply
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val README: String = "file:///README.md"
private const val TEMPLATE: String = "file:///{path}"
private const val ANY: String = "file:///a.txt"
private const val FIXED: String = "fixed"
private const val PATH: String = "path"
private const val REVIEW: String = "files_review"
private const val CODE: String = "code"

private const val REPLACED: Int = 3
private const val RETURNED: Int = 5

private val ada: Caller = Caller(principal("ada"))
private val tooDeep = callContext { depth = ContributionLimits.MAX_CALL_DEPTH + 1 }

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogLookupTest : FunSpec({
    test("reads a resource by its URI and otherwise by the first template that matches") {
        val catalog = catalogOf(library())

        catalog.read(README).reply() shouldBe answerOf(uri = README, text = FIXED)
        catalog.read(ANY).reply() shouldBe answerOf(uri = ANY, text = "{path=a.txt}")
        catalog.read("file:///a/b") shouldBe CallOutcome.Unknown
        catalog.read(README, tooDeep) shouldBe CallOutcome.Refused(Refusal.TooDeep)
    }

    test("shows one tool to those who may see it") {
        val catalog = catalogOf(files()) { visibility = Visibility { _, caller -> caller == ada } }

        catalog.toolFor(READ, ada)?.name shouldBe READ
        catalog.toolFor(READ, Caller.ANONYMOUS).shouldBeNull()
        catalog.toolFor("files_none", ada).shouldBeNull()
    }

    test("hides resources, templates and prompts from callers who must not see them") {
        val catalog = catalogOf(library()) { visibility = Visibility { _, caller -> caller == ada } }
        val target = CompletionTarget.Prompt(REVIEW)

        catalog.read(README) shouldBe CallOutcome.Unknown
        catalog.read(ANY) shouldBe CallOutcome.Unknown
        catalog.render(REVIEW, mapOf(CODE to "x")) shouldBe CallOutcome.Unknown
        catalog.complete(emptyQuery(target, CODE)) shouldBe CallOutcome.Unknown
        catalog.updatesOf(README, Caller.ANONYMOUS).shouldBeNull()
        catalog.read(README, callContext { caller = ada }).reply() shouldBe answerOf(uri = README, text = FIXED)
    }

    test("renders a prompt with the arguments it declares") {
        val catalog = catalogOf(library())

        catalog.render(REVIEW, mapOf(CODE to "x")).reply() shouldBe
            PromptResult(listOf(PromptMessage.user("files_review {code=x}")))
        catalog.render(REVIEW, mapOf("a/b~" to "x")) shouldBe
            invalid("/code" to "is required", "/a~1b~0" to "is not declared")
        catalog.render(REVIEW, mapOf(CODE to "x"), tooDeep) shouldBe CallOutcome.Refused(Refusal.TooDeep)
        catalog.render("files_unknown") shouldBe CallOutcome.Unknown
    }

    test("suggests values for arguments and variables") {
        val catalog = catalogOf(library())
        val prompt = CompletionTarget.Prompt(REVIEW)
        val template = CompletionTarget.Template(TEMPLATE)
        val unknown = CompletionTarget.Template("a://{b}")
        val typed = CompletionQuery(
            target = prompt,
            argument = CODE,
            value = "ma",
            resolved = mapOf("style" to "strict"),
        )

        catalog.complete(typed).reply() shouldBe Completion(listOf("code ma {style=strict}"))
        catalog.complete(typed, tooDeep) shouldBe CallOutcome.Refused(Refusal.TooDeep)
        catalog.complete(emptyQuery(template, PATH)).reply() shouldBe Completion.NONE
        catalog.complete(emptyQuery(prompt, "other")) shouldBe invalid("" to "is no argument that can be completed")
        catalog.complete(emptyQuery(unknown, "b")) shouldBe CallOutcome.Unknown
        typed.toString() shouldBe """CompletionQuery(Prompt("files_review"), "code")"""
    }

    test("tells about updates of a resource, and of the one that takes its place") {
        runTest {
            val changes = MutableSharedFlow<Unit>()
            val others = MutableSharedFlow<Unit>()
            val catalog = catalogOf(watched { changes.collect { emit(Unit) } })
            val seen = mutableListOf<Unit>()
            val watching = launch { catalog.updatesOf(README, ada)?.toList(seen) }
            val tells: suspend (MutableSharedFlow<Unit>) -> Int = { flow ->
                runCurrent()
                flow.emit(Unit)
                runCurrent()
                seen.size
            }
            tells(changes) shouldBe 1

            val _ = catalog.replace(watched { others.collect { emit(Unit) } })
            tells(others) shouldBe REPLACED
            changes.subscriptionCount.value shouldBe 0

            catalog.remove(setOf(FILES))
            catalog.updatesOf(README, ada).shouldBeNull()
            tells(others) shouldBe REPLACED
            others.subscriptionCount.value shouldBe 0

            val _ = catalog.add(watched { others.collect { emit(Unit) } })
            tells(others) shouldBe RETURNED
            catalog.close()
            watching.join()
        }
    }

    test("a source of updates that fails or ends is quiet until another one comes") {
        runTest {
            val catalog = catalogOf(watched { error("gone") })
            val seen = mutableListOf<Unit>()
            val watching = launch { catalog.updatesOf(README, ada)?.toList(seen) }
            runCurrent()
            seen.size shouldBe 0
            val _ = catalog.replace(library())
            runCurrent()
            seen.size shouldBe 1
            catalog.close()
            watching.join()
            seen.size shouldBe 1
        }
    }

    test("a resource that does not tell of its changes says so") {
        val catalog = catalogOf(library())
        catalog.updatesOf(README, ada).shouldBeNull()
    }
})

private fun watched(source: suspend FlowCollector<Unit>.() -> Unit): Contribution = contribution(FILES) {
    resource(uri = README, name = "readme") {
        updates = flow(source)
        read { request -> answerOf(uri = request.uri, text = FIXED) }
    }
}

private fun library(): Contribution = contribution(FILES) {
    resource(uri = README, name = "readme") { read { request -> answerOf(uri = request.uri, text = FIXED) } }
    template(
        uriTemplate = TEMPLATE,
        name = "file",
    ) { read { request -> answerOf(uri = request.uri, text = "${request.variables}") } }
    prompt("review") {
        argument(CODE) { isRequired = true }
        argument("style")
        render { request -> PromptResult(listOf(PromptMessage.user("${request.name} ${request.arguments}"))) }
        complete(
            Completer { request ->
                Completion(listOf("${request.argument} ${request.value} ${request.resolved}"))
            },
        )
    }
}

private fun answerOf(uri: String, text: String): ResourceResult = ResourceResult(ResourceContents.Text(uri, text))

private fun emptyQuery(target: CompletionTarget, argument: String): CompletionQuery =
    CompletionQuery(target = target, argument = argument, value = "")
