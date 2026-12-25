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
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

private const val FORM: String = "application/x-www-form-urlencoded"

private const val MULTIPART: String = "multipart/form-data"

private const val NOTHING: String = "responses: {'204': {description: done}}"

private const val WHOLE: String = """{"name":"ab","iban":"x"}"""

private const val LACKING: String = """{"name":"ab"}"""

private const val LONG: String = """{"word":"abcd"}"""

private const val SHORT: String = """{"word":"abc"}"""

private const val WORD: String =
    $$"{name: word, in: query, schema: {allOf: [{$ref: '#/components/schemas/Text'}], maxLength: 3}}"

private fun wordOf(schema: String): String = """{"type":"object","properties":{"word":$schema}}"""

private val inheriting: Map<String, String> = mapOf(
    "Basis" to """{"type":"object","properties":{"name":{"type":"string"},"iban":{"type":"string"}}}""",
    "Text" to """{"type":"string"}""",
    "InMember" to $$"""{"allOf":[{"$ref":"#/components/schemas/Basis"},{"required":["iban"]}]}""",
    "BesideReference" to $$"""{"$ref":"#/components/schemas/Basis","required":["iban"]}""",
    "BesideAll" to $$"""{"allOf":[{"$ref":"#/components/schemas/Basis"}],"required":["iban"]}""",
    "Depending" to $$"""{"allOf":[{"$ref":"#/components/schemas/Basis"},{"dependentRequired":{"name":["iban"]}}]}""",
    "LimitedReference" to wordOf($$"""{"$ref":"#/components/schemas/Text","maxLength":3}"""),
    "LimitedAll" to wordOf($$"""{"allOf":[{"$ref":"#/components/schemas/Text"}],"maxLength":3}"""),
    "LimitedMember" to wordOf($$"""{"allOf":[{"$ref":"#/components/schemas/Text"},{"pattern":"^.{0,3}$"}]}"""),
    "LimitedOption" to wordOf($$"""{"oneOf":[{"$ref":"#/components/schemas/Text"},{"type":"null"}],"maxLength":3}"""),
)

private val lacking: List<String> = listOf("InMember", "BesideReference", "BesideAll", "Depending")

private val limited: List<String> = listOf("LimitedReference", "LimitedAll", "LimitedMember", "LimitedOption")

private fun partsOf(vararg names: String): String {
    val parts = names.map { name -> """--b|Content-Disposition: form-data; name="$name"||x|""" }
    return (parts.joinToString("") + "--b--|").replace(oldValue = "|", newValue = "\r\n")
}

class InheritedRulesTest : FunSpec({
    test("a rule in a member of allOf, beside a reference or beside a choice with null holds on the server") {
        val document = BodyDocument(inheriting)
        val generation = document.generation()
        generation.diagnostics.shouldBeEmpty()
        val lackingBodies = lacking.associateWith { listOf(WHOLE, LACKING, "{}") }
        val bodies = lackingBodies + limited.associateWith { listOf(SHORT, LONG) }

        ServedBodies.of(generation) { served ->
            bodies.forEach { [name, texts] ->
                texts.forEach { text ->
                    val isValid = document.schemaOf(name).validate(Json.parseToJsonElement(text)).isValid
                    withClue("$name $text") {
                        served.at("named$name").accepts(text) shouldBe isValid
                        served.at("inline$name").accepts(text) shouldBe isValid
                    }
                }
            }
        }
    }

    test("a form and a multipart body inherit fields and rules like JSON") {
        val inherited = inheriting.filterKeys { name -> name == "Basis" || name in lacking }
        val operations = lacking.flatMap { name -> listOf("named$name", "inline$name") }
        val multipart = MediaType.parse("$MULTIPART; boundary=b")

        ServedBodies.of(BodyDocument(inherited, FORM).generation()) { served ->
            operations.forEach { name ->
                val body = served.at(name, MediaType.FormUrlEncoded)
                body.accepts("name=a&iban=x") shouldBe true
                body.accepts("name=a") shouldBe false
            }
        }
        ServedBodies.of(BodyDocument(inherited, MULTIPART).generation()) { served ->
            operations.forEach { name ->
                val body = served.at(name, multipart)
                body.accepts(partsOf("name", "iban")) shouldBe true
                body.accepts(partsOf("name")) shouldBe false
            }
        }
    }

    test("a parameter keeps the rule beside its allOf") {
        val operation = "/words: {get: {operationId: words, parameters: [$WORD], $NOTHING}}"
        val generation = serverGenerationOf(paths(operation) + schemas(listOf("Text: {type: string}")))
        generation.diagnostics.shouldBeEmpty()

        ServedBodies.of(generation) { served ->
            listOf("word=abc", "word=abcd").map { text -> served.takes(operation = "words", query = text) } shouldBe
                listOf(true, false)
        }
    }
})
