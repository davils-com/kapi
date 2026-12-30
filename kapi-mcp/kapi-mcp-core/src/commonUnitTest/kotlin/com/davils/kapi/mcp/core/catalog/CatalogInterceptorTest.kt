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
import com.davils.kapi.mcp.core.call.CallInterceptor
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.fixture.reading
import com.davils.kapi.mcp.core.fixture.reply
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val DONE: String = "done"
private const val PATH: String = "path"

class CatalogInterceptorTest : FunSpec({
    test("run in order: the application, others by their namespace and the own ones") {
        val seen = mutableListOf<String>()

        fun marking(name: String) = CallInterceptor { call, next ->
            seen += name
            next(call)
        }

        fun watching(namespace: String): Contribution = contribution(namespace) { intercept(marking(namespace)) }
        val own = contribution(FILES) {
            reading { ToolResult.text(DONE) }
            intercept(marking(FILES))
        }
        val catalog = catalogOf(watching("zoo"), own, watching("bees")) {
            interceptorReach = InterceptorReach.All
            intercept(marking("application"))
        }

        catalog.call(READ, arguments()).text() shouldBe DONE
        seen shouldContainExactly listOf("application", "bees", "zoo", FILES)
    }

    test("see only their own calls by default") {
        val seen = mutableListOf<String>()
        val other = contribution("other") {
            intercept(
                CallInterceptor { call, next ->
                    seen += call.name
                    next(call)
                },
            )
        }

        val catalog = catalogOf(files(), other)
        catalog.call(READ, arguments()).text() shouldBe DONE
        seen.shouldBeEmpty()
    }

    test("can refuse, answer and fail") {
        val refusal = CallOutcome.Refused(Refusal.Intercepted, "not at night")
        val interceptors = listOf(
            CallInterceptor { _, _ -> refusal },
            CallInterceptor { _, _ -> CallOutcome.Answered(ToolResult.text("cached")) },
            CallInterceptor { _, _ -> error("broken") },
        )
        val outcomes = interceptors.map { interceptor ->
            catalogOf(files()) { intercept(interceptor) }.call(READ, arguments())
        }

        outcomes shouldContainExactly listOf(
            refusal,
            CallOutcome.Answered(ToolResult.text("cached")),
            CallOutcome.Failed("IllegalStateException"),
        )
    }

    test("change the arguments, which are checked again, and nothing else") {
        val echo = contribution(FILES) {
            reading(block = { input = objectSchema(PATH) }) { call ->
                ToolResult.structured(arguments(PATH to call.arguments.toString(), "by" to "${call.context.caller}"))
            }
        }
        val ada = callContext { caller = Caller(principal("ada")) }
        val stolen = mutableListOf<ToolCall>()
        val changing = catalogOf(echo) {
            intercept(
                CallInterceptor { call, next ->
                    stolen += call
                    next(stolen.first().withArguments(arguments(PATH to "changed")))
                },
            )
        }
        val removing = catalogOf(echo) {
            intercept(CallInterceptor { call, next -> next(call.withArguments(arguments())) })
        }
        val given = arguments(PATH to "a")

        changing.call(READ, given, ada)
        changing.call(READ, given).reply() shouldBe
            ToolResult.structured(arguments(PATH to """{"path":"changed"}""", "by" to "${Caller.ANONYMOUS}"))
        removing.call(READ, given) shouldBe invalid("/$PATH" to "is required")
    }
})
