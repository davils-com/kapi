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

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.refusedOf
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val EVENT: String = "eventId: {type: string}"

private const val OWNER: String = $$"{$ref: '#/components/schemas/Owner'}"

private const val CHOICE: String = $$"[{$ref: '#/components/schemas/Created'}, {$ref: '#/components/schemas/Removed'}]"

private const val CREATED: String = """{"kind":"created","what":"x"}"""

private val members: List<String> = listOf(
    "Created: {type: object, required: [kind, what], properties: {kind: {const: created}, what: {type: string}}}",
    "Removed: {type: object, required: [kind, why], properties: {kind: {const: removed}, why: {type: string}}}",
    "Owner: {type: object, required: [owner], properties: {owner: {type: string}}}",
)

private val refused: Map<String, String> = mapOf(
    "properties" to "properties: {$EVENT}",
    "required" to "required: [eventId]",
    "allOf" to "allOf: [$OWNER]",
    "additionalProperties" to "additionalProperties: false",
    "dependentRequired" to "dependentRequired: {kind: [eventId]}",
)

private const val NOTE: String = "{type: string}"

private const val SHORT: String = "{type: string, maxLength: 3}"

private val repeated: Map<String, String> = mapOf(
    "true" to NOTE,
    "{}" to "{type: integer}",
    NOTE to SHORT,
    SHORT to SHORT,
)

private val differing: Map<String, String> = mapOf(
    NOTE to "{type: integer}",
    "{type: string}, more: {}" to "true",
    SHORT to "{type: string, maxLength: 4}",
)

private suspend fun sharing(own: String, member: String): List<String> {
    val [created, removed, owner] = members
    val noted = listOf(created, removed).map { line -> line.dropLast(2) + ", note: $member, more: {}}}" }
    val event = "Event: {type: object, properties: {note: $own}, oneOf: $CHOICE}"
    return generationOf(schemas(noted + owner + event)).diagnostics.map(Diagnostic::message)
}

private fun pointerOf(found: Diagnostic): String {
    val location = found.location.shouldNotBeNull()
    return location.pointer.toString()
}

private val posting: List<String> = listOf(
    "paths:",
    "  /events:",
    "    post:",
    "      operationId: event",
    "      requestBody:",
    "        required: true",
    $$"        content: {application/json: {schema: {$ref: '#/components/schemas/Event'}}}",
    "      responses: {'204': {description: done}}",
)

class SharedShapeTest : FunSpec({
    refused.forEach { [keyword, line] ->
        test("$keyword next to a choice is refused with its place when a member does not repeat it") {
            listOf("oneOf", "anyOf").forEach { choice ->
                val event = "Event: {type: object, $line, $choice: $CHOICE}"
                val found = refusedOf(schemas(members + event)).diagnostics

                withClue("$choice $found") {
                    val codes = found.map(Diagnostic::code)
                    codes.toSet() shouldBe setOf(CodegenCodes.SCHEMA_UNSUPPORTED)
                    found.first().message shouldContain "next to $choice"
                    pointerOf(found.first()) shouldBe "/components/schemas/Event"
                }
            }
        }
    }

    test("anyOf next to oneOf is refused with its place") {
        val both = "Both: {type: object, oneOf: $CHOICE, anyOf: [$OWNER, {type: object, properties: {$EVENT}}]}"
        val found = refusedOf(schemas(members + both)).diagnostics

        found.first().message shouldContain "anyOf next to oneOf"
        pointerOf(found.first()) shouldBe "/components/schemas/Both"
    }

    test("what every member declares itself may stand next to the choice") {
        val repeated = "Event: {type: object, required: [kind], oneOf: $CHOICE}"
        val generation = serverGenerationOf(posting + schemas(members + repeated))
        generation.diagnostics.shouldBeEmpty()

        ServedBodies.of(generation) { served ->
            val event = served.at("event")
            listOf(CREATED, """{"what":"x"}""", """{"kind":"created"}""").map { body -> event.accepts(body) } shouldBe
                listOf(true, false, false)
        }
    }

    context("a property next to a choice") {
        repeated.forEach { [own, member] ->
            test("may stand there when every member declares it the same way: $own as $member") {
                sharing(own, member).shouldBeEmpty()
            }
        }

        differing.forEach { [own, member] ->
            test("is refused when a member declares it in another way: $own as $member") {
                val found = sharing(own, member)

                found.single() shouldContain """the property "note" next to oneOf, which the member "Created""""
            }
        }
    }
})
