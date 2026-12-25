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
import com.davils.kapi.codegen.core.fixture.samplesOf
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json

private const val BOTH: String = """"a\r\nb""""

private const val FEED: String = """"a\nb""""

private const val RETURN: String = """"a\rb""""

private const val PLAIN: String = """"ab""""

private const val TAG: String = "#/components/schemas"

private val schemas: Map<String, String> = mapOf(
    "Pattern" to """{"type":"string","pattern":"^[^\r\n]*$"}""",
    "Choice" to """{"type":"string","enum":["a\r\nb","ab"]}""",
    "Constant" to """{"type":"string","const":"a\r\nb"}""",
    "First" to """{"type":"object","required":["kind"],"properties":{"kind":{"type":"string"}}}""",
    "Second" to """{"type":"object","required":["kind"],"properties":{"kind":{"type":"string"}}}""",
    "Tagged" to $$"""{"oneOf":[{"$ref":"$$TAG/First"},{"$ref":"$$TAG/Second"}],""" +
        """"discriminator":{"propertyName":"kind","mapping":{"a\r\nb":"$TAG/First","ab":"$TAG/Second"}}}""",
)

class LineBreakRulesTest : FunSpec({
    test("a pattern, an enum and a const keep their carriage returns and line feeds") {
        val document = BodyDocument(schemas)

        ServedBodies.of(document.generation()) { served ->
            listOf("Pattern", "Choice", "Constant").forEach { name ->
                listOf(BOTH, FEED, RETURN, PLAIN).forEach { text ->
                    val isValid = document.schemaOf(name).validate(Json.parseToJsonElement(text)).isValid
                    withClue("$name $text") { served.at("named$name").accepts(text) shouldBe isValid }
                }
            }
            listOf(BOTH, FEED, PLAIN).map { tag -> served.at("namedTagged").accepts("""{"kind":$tag}""") } shouldBe
                listOf(true, false, true)
        }
    }

    test("a sample keeps them too") {
        val note = """Note: {type: object, properties: {text: {type: string, example: "a\r\nb"}}}"""
        val samples = samplesOf(listOf(note))

        samples shouldContain """text = "a" + "\u000d\u000a" + "b""""
    }
})
