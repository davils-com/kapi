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

import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.fixture.kotlinOf
import com.davils.kapi.codegen.core.fixture.pet
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val MARK: String = "@NeverNull"

private const val TO_TEXT: String = $$"{$ref: '#/components/schemas/Text'}"

private const val TO_SELF: String = $$"{$ref: '#/components/schemas/Self'}"

private const val TO_NOTE: String = $$"{$ref: '#/components/schemas/Note'}"

private val refusing: List<String> = listOf(
    "{type: string}",
    "{type: array, items: {type: string}}",
    "{enum: [a, b]}",
    "{const: a}",
    TO_TEXT,
    TO_NOTE,
    "{allOf: [$TO_NOTE]}",
    $$"{oneOf: [{$ref: '#/components/schemas/Note'}, {$ref: '#/components/schemas/Free'}]}",
)

private val taking: List<String> = listOf(
    "{type: [string, 'null']}",
    "{enum: [a, null]}",
    "{}",
    "true",
    "{minLength: 1}",
    "{anyOf: [$TO_TEXT, {type: 'null'}]}",
    TO_SELF,
)

private val components: List<String> = listOf(
    "Text: {type: string}",
    $$"Self: {$ref: '#/components/schemas/Self'}",
    "Note: {type: object, required: [id], properties: {id: {type: string}, kind: {type: string}, " +
        "size: {type: integer}}}",
    "Free: {type: object, required: [free], properties: {free: {type: boolean}, kind: {type: string}}}",
    $$"Either: {oneOf: [{$ref: '#/components/schemas/Note'}, {$ref: '#/components/schemas/Free'}]}",
    $$"Held: {type: object, properties: {notes: {type: array, items: {$ref: '#/components/schemas/Note'}}}}",
)

private fun posting(name: String): String {
    val content = $$"application/json: {schema: {$ref: '#/components/schemas/$$name'}}"
    return "  /$name: {post: {operationId: ${name.lowercase()}, requestBody: {required: true, content: {$content}}, " +
        "responses: {'204': {description: done}}}}"
}

private val served: List<String> =
    listOf("paths:") + listOf("Note", "Either", "Held").map(::posting) + schemas(components - components[1])

private const val EITHER: String = "either"

private const val NOTE: String = "note"

class NeverNullTest : FunSpec({
    context("an optional property whose schema") {
        refusing.forEach { schema ->
            test("refuses null is marked: $schema") {
                kotlinOf(pet("a: $schema") + components - components[1]) shouldContain MARK
            }
        }

        (taking - TO_SELF).forEach { schema ->
            test("takes null is not marked: $schema") {
                kotlinOf(pet("a: $schema") + components.first()).contains(MARK) shouldBe false
            }
        }
    }

    test("a required property is not marked, since its type refuses null") {
        kotlinOf(pet("a: {type: string}", required = "a")).contains(MARK) shouldBe false
    }

    test("a server refuses null for an optional property wherever its schema does") {
        ServedBodies.of(serverGenerationOf(served)) { bodies ->
            val outcomes = mapOf(
                NOTE to """{"id":"1","size":null}""",
                "held" to """{"notes":[{"id":"1","kind":null}]}""",
                EITHER to """{"id":"1","kind":null}""",
            ).map { [name, body] -> bodies.at(name).accepts(body) }

            outcomes shouldBe listOf(false, false, false)
            bodies.at(NOTE).accepts("""{"id":"1"}""") shouldBe true
            bodies.at(EITHER).accepts("""{"free":true}""") shouldBe true
        }
    }

    test("the members of a choice are read as strictly as any other object") {
        ServedBodies.of(serverGenerationOf(served)) { bodies ->
            val either = bodies.at(EITHER)

            either.accepts("""{"id":"1","size":"5"}""") shouldBe false
            either.accepts("""{"id":"1","size":5}""") shouldBe true
        }
    }
})
