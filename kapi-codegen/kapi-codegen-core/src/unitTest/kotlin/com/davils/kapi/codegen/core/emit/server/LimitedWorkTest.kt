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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.fixture.BodyDocument
import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.fixture.kotlinTextOf
import com.davils.kapi.runtime.core.problem.ProblemViolation
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val WORD: String = """{"type":"string","maxLength":2,"pattern":"^a"}"""

private const val WORDS: String = """{"type":"array","maxItems":2,"uniqueItems":true,"items":$WORD}"""

private const val BY_KEY: String = """{"type":"object","maxProperties":1,"additionalProperties":$WORD}"""

private const val NAMED_WORD: String = "Word"

private const val NAMED_WORDS: String = "Words"

private const val NAMED_BY_KEY: String = "ByKey"

private const val MISMATCH: String = "must match ^a"

private const val NESTED: String = "Nested"

private const val TOO_LONG: String = "must have at most 2 characters"

private const val TOO_MANY: String = "must have at most 1 entries"

private const val MOST_TWO: String = "must have at most 2 items"

private val schemas: Map<String, String> = mapOf(
    NAMED_WORD to WORD,
    NAMED_WORDS to WORDS,
    NAMED_BY_KEY to BY_KEY,
    "Owner" to """{"type":"object","properties":{"word":$WORD,"words":$WORDS,"byKey":$BY_KEY}}""",
    NESTED to """{"type":"array","maxItems":1,"items":$WORDS}""",
)

private val messages: Map<Pair<String, String>, List<String>> = mapOf(
    (NAMED_WORD to """"xyz"""") to listOf(TOO_LONG),
    (NAMED_WORD to """"xy"""") to listOf(MISMATCH),
    (NAMED_WORDS to """["x","x","x"]""") to listOf(MOST_TWO),
    (NAMED_WORDS to """["x","y"]""") to listOf(MISMATCH, MISMATCH),
    (NAMED_BY_KEY to """{"a":"x","b":"y"}""") to listOf(TOO_MANY),
    (NAMED_BY_KEY to """{"a":"x"}""") to listOf(MISMATCH),
    ("Owner" to """{"word":"xyz","words":["x","x","x"],"byKey":{"a":"x","b":"y"}}""") to
        listOf(TOO_LONG, MOST_TWO, TOO_MANY),
    (NESTED to """[["x"],["x"]]""") to listOf("must have at most 1 items"),
    (NESTED to """[["x","x","x"]]""") to listOf(MOST_TWO),
)

class LimitedWorkTest : FunSpec({
    test("a value above its limit is refused by the limit alone, and no pattern runs on it or its elements") {
        val generation = BodyDocument(schemas).generation()

        ServedBodies.of(generation) { served ->
            messages.forEach { [case, expected] ->
                val [name, body] = case
                val found = served.at("named$name").violations(body)
                withClue("$name $body") { found.map(ProblemViolation::message) shouldBe expected }
            }
        }
    }

    test("a pattern is guarded by the limit in the generated code") {
        val generation = BodyDocument(schemas).generation()

        kotlinTextOf(generation) shouldContain "if (Constraints.length(word) <= 2) {"
        kotlinTextOf(generation) shouldContain "if (words.size <= 2) {"
    }
})
