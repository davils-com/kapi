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

package com.davils.kapi.codegen.core.emit.client

import com.davils.kapi.codegen.core.fixture.AnsweredCall
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schemas
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.seconds

private val answered: List<String> = responses(
    $$"'200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pets'}}}}",
)

private val pets: List<String> = schemas(
    listOf(
        $$"Pets: {type: array, maxItems: 2, items: {$ref: '#/components/schemas/Pet'}}",
        "Pet: {type: object, required: [name], properties: {name: {type: string, maxLength: 3}, kind: {enum: [cat]}}}",
    ),
)

private val document: List<String> = answered + pets

class AnswerRulesTest : FunSpec({
    test("a client reports an answer that breaks its schema as malformed and one with a new enum value as read")
        .config(timeout = 60.seconds) {
            val answers = listOf(
                """[{"name":"rex","kind":"cat"}]""",
                """[{"name":"rex","kind":"dog"}]""",
                """[{"name":"rex"},{"name":"secret"}]""",
                """[{"name":"a"},{"name":"b"},{"name":"c"}]""",
            )
            val results = AnsweredCall.results(document, answers)

            results.map { result -> result.substringBefore('(') } shouldBe listOf("Ok", "Ok", "Malformed", "Malformed")
            results[2] shouldContain "[1].name kapi.runtime.constraint.max-length"
            results.none { result -> "secret" in result } shouldBe true
        }
})
