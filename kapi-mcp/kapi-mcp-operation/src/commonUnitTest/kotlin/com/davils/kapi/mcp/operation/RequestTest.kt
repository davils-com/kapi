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

package com.davils.kapi.mcp.operation

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.operation.fixture.Api
import com.davils.kapi.mcp.operation.fixture.CREATED
import com.davils.kapi.mcp.operation.fixture.CREATE_PET
import com.davils.kapi.mcp.operation.fixture.FIND_PETS
import com.davils.kapi.mcp.operation.fixture.GET_PET
import com.davils.kapi.mcp.operation.fixture.GRADE_PET
import com.davils.kapi.mcp.operation.fixture.LIST_PETS
import com.davils.kapi.mcp.operation.fixture.NO_CONTENT
import com.davils.kapi.mcp.operation.fixture.OK
import com.davils.kapi.mcp.operation.fixture.answer
import com.davils.kapi.runtime.core.parameter.ParameterEntry
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val PET: String = """{"id": 7}"""

private const val PETS: String = "[]"

private const val LIMIT: String = "limit"

private const val UNSENDABLE_TAGS: String = "The argument tags cannot be sent"

private const val FILTERED: String =
    """{"tags": ["a", "b"], "filter": {"age": 3.0, "none": null}, "trace": "t1", "session": "s1"}"""

class RequestTest : FunSpec({
    context("the path") {
        test("takes its parameters encoded, and the request keeps what every one has in common") {
            val api = Api { answer(OK, PET) }
            api.result(tool = GET_PET, arguments = """{"petId": 7}""")

            api.call.path shouldBe "/pets/7"
            api.call.method shouldBe "GET"
            api.call.accept
                .single()
                .toString() shouldBe "application/json"
            api.call.security
                .single()
                .single()
                .scheme shouldBe "key"
        }

        test("cannot be left by an argument") {
            val api = Api { answer(NO_CONTENT) }

            api.failure(tool = GRADE_PET, arguments = """{"petId": ".."}""") shouldBe
                listOf("The argument petId cannot be part of the path")
            api.result(tool = GRADE_PET, arguments = """{"petId": "a/b?c"}""").isError shouldBe false
            api.call.path shouldBe "/pets/a%2Fb%3Fc/grade"
        }

        test("is never built without its parameter") {
            val api = Api { answer(NO_CONTENT) }

            api.failure(GRADE_PET) shouldBe listOf("The argument petId cannot be sent")
            api.failure(
                tool = GRADE_PET,
                arguments = """{"petId": null}""",
            ) shouldBe listOf("The argument petId cannot be sent")
            api.calls.shouldBeEmpty()
        }
    }

    context("the parameters") {
        test("go where the operation takes them, a missing one nowhere") {
            val api = Api { answer(OK, PETS) }
            api.result(
                tool = LIST_PETS,
                arguments = FILTERED,
            )

            api.call.query shouldContainExactly listOf(
                ParameterEntry(name = "tags", value = "a,b"),
                ParameterEntry(name = "filter[age]", value = "3"),
                ParameterEntry(name = LIMIT, value = "20"),
            )
            api.call.headers shouldContainExactly listOf(ParameterEntry(name = "X-Trace", value = "t1"))
            api.call.cookies shouldContainExactly listOf(ParameterEntry(name = "session", value = "s1"))
        }

        test("a fixed value wins over one a model sends") {
            val api = Api { answer(OK, PETS) }
            api.result(tool = LIST_PETS, arguments = """{"limit": 100000, "tags": null}""")

            api.call.query shouldContainExactly listOf(ParameterEntry(name = LIMIT, value = "20"))
        }

        test("a value that is nested too deeply for its place is refused") {
            val api = Api { answer(OK, PETS) }

            api.failure(tool = LIST_PETS, arguments = """{"tags": [["a"]]}""") shouldBe listOf(UNSENDABLE_TAGS)
            api.failure(tool = LIST_PETS, arguments = """{"tags": [null]}""") shouldBe listOf(UNSENDABLE_TAGS)
            api.failure(tool = LIST_PETS, arguments = """{"filter": {"age": {"from": 1}}}""") shouldBe
                listOf("The argument filter cannot be sent")
            api.calls.shouldBeEmpty()
        }

        test("a header cannot be split by a line break") {
            val api = Api { answer(OK, PETS) }

            api.failure(tool = LIST_PETS, arguments = """{"trace": "a\r\nX-Evil: 1"}""") shouldBe
                listOf("The argument X-Trace cannot be sent")
            api.calls.shouldBeEmpty()
        }

        test("a number keeps its digits, and only a whole one loses its fraction") {
            val api = Api { answer(OK, PETS) }
            api.result(
                tool = LIST_PETS,
                arguments = """{"tags": [1.0, 1e3, 0.5, 12345678901234567890, 1e300, true, "1.0"]}""",
            )

            api.call.query
                .first()
                .value shouldBe "1,1000,0.5,12345678901234567890,1e300,true,1.0"
        }

        test("the whole query is the JSON of its argument") {
            val api = Api { answer(OK, PETS) }
            api.result(tool = FIND_PETS, arguments = """{"query": {"name": "Rex"}}""")
            api.result(tool = FIND_PETS, arguments = """{"query": {"age": {"from": 1}}}""")

            api.calls.map { call -> call.queryString } shouldContainExactly
                listOf("%7B%22name%22%3A%22Rex%22%7D", "%7B%22age%22%3A%7B%22from%22%3A1%7D%7D")
        }
    }

    context("the body") {
        test("is the JSON of its argument") {
            val api = Api { answer(CREATED) }
            api.result(tool = CREATE_PET, arguments = """{"body": {"name": "Rex", "tags": [1, null]}}""")

            api.body shouldBe """{"name":"Rex","tags":[1,null]}"""
            val sent = api.call.body.shouldNotBeNull()
            sent.contentType.toString() shouldBe "application/json"
        }

        test("is left out when a model sends none") {
            val api = Api { answer(CREATED) }
            api.result(CREATE_PET)

            api.call.body.shouldBeNull()
        }

        test("that breaks its schema never reaches the API") {
            val api = Api { answer(CREATED) }
            val outcome = api.outcome(tool = CREATE_PET, arguments = """{"body": {"tag": "dog"}}""")
            val invalid = outcome.shouldBeInstanceOf<CallOutcome.Invalid>()

            invalid.problems.first().pointer shouldBe "/body"
            api.calls.shouldBeEmpty()
        }

        test("a form holds the members as fields, a list once for each item") {
            val api = Api { answer(NO_CONTENT) }
            val form = """{"grade": "A b", "years": [1, 2], "details": {"by": "Kim"}, "note": null, "deep": {"a": 1}}"""
            api.result(tool = GRADE_PET, arguments = """{"petId": 1, "body": $form}""")

            api.body shouldBe "grade=A+b&years=1&years=2&details=%7B%22by%22%3A%22Kim%22%7D&deep=%7B%22a%22%3A1%7D"
        }

        test("a form that is no object is refused") {
            val api = Api { answer(NO_CONTENT) }

            api.failure(tool = GRADE_PET, arguments = """{"petId": 1, "body": "grade=A"}""") shouldBe
                listOf("The argument body cannot be sent")
            api.calls.shouldBeEmpty()
        }
    }
})
