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

import com.davils.kapi.codegen.core.fixture.AnsweredCall
import com.davils.kapi.codegen.core.fixture.BodyDocument
import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schemas
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.seconds

private const val CITY: String = """"properties":{"city":{"type":"string"}}"""

private const val CHOICE: String =
    $$""""oneOf":[{"$ref":"#/components/schemas/Cat"},{"$ref":"#/components/schemas/Dog"}]"""

private const val CAT: String = """{"type":"object","required":["cat"],"properties":{"cat":{"type":"string"}}}"""

private const val DOG: String = """{"type":"object","required":["dog"],"properties":{"dog":{"type":"string"}}}"""

private const val ADDRESS: String = "Address"

private const val LEVEL: String = "Level"

private const val EITHER: String = "Either"

private val values: Map<String, String> = mapOf(
    ADDRESS to "{}",
    LEVEL to """"low"""",
    EITHER to """{"cat":"x"}""",
)

private val versions: Map<String, Map<String, String>> = mapOf(
    "3.0.3" to mapOf(
        ADDRESS to """{"type":"object","nullable":true,$CITY}""",
        LEVEL to """{"type":"string","nullable":true,"enum":["low","high",null]}""",
        EITHER to """{"type":"object","nullable":true,$CHOICE}""",
    ),
    "3.1.0" to mapOf(
        ADDRESS to """{"type":["object","null"],$CITY}""",
        LEVEL to """{"enum":["low","high",null]}""",
        EITHER to """{"type":["object","null"],$CHOICE}""",
    ),
)

private val strict: Map<String, String> = mapOf(
    ADDRESS to """{"type":"object",$CITY}""",
    LEVEL to """{"type":"string","enum":["low","high"]}""",
    EITHER to """{$CHOICE}""",
)

private fun ownerOf(name: String): String {
    val target = $$"""{"$ref":"#/components/schemas/$$name"}"""
    val list = """{"type":"array","items":$target}"""
    val map = """{"type":"object","additionalProperties":$target}"""
    return """{"type":"object","required":["one"],"properties":{"one":$target,"list":$list,"map":$map}}"""
}

private fun documentOf(version: String, targets: Map<String, String>): BodyDocument {
    val owners = targets.keys.associate { name -> "Owner$name" to ownerOf(name) }
    return BodyDocument(targets + owners + mapOf("Cat" to CAT, "Dog" to DOG), version = version)
}

private fun nullsIn(value: String): List<String> = listOf(
    """{"one":null}""",
    """{"one":$value,"list":[null]}""",
    """{"one":$value,"map":{"a":null}}""",
)

class NullableReferenceTest : FunSpec({
    versions.forEach { [version, targets] ->
        test("a reference to a nullable object, enum or union takes null in $version") {
            val generation = documentOf(version, targets).generation()
            generation.codes() shouldBe emptyList()

            ServedBodies.of(generation) { served ->
                values.forEach { [name, value] ->
                    val owner = served.at("namedOwner$name")
                    val accepted = (nullsIn(value) + """{"one":$value}""").map { body -> owner.accepts(body) }
                    withClue(name) { accepted shouldBe List(size = 4) { true } }
                }
            }
        }

        test("a reference to one that is not nullable refuses null in $version") {
            ServedBodies.of(documentOf(version, strict).generation()) { served ->
                values.forEach { [name, value] ->
                    val owner = served.at("namedOwner$name")
                    owner.accepts("""{"one":$value,"list":[$value],"map":{"a":$value}}""") shouldBe true
                    val accepted = nullsIn(value).filter { body -> owner.accepts(body) }
                    withClue(name) { accepted shouldBe emptyList() }
                }
            }
        }
    }

    test("a client reads null behind a reference").config(timeout = 60.seconds) {
        val content = $$"{application/json: {schema: {$ref: '#/components/schemas/Person'}}}"
        val components = schemas(
            listOf(
                "Address: {type: [object, 'null'], properties: {city: {type: string}}}",
                "Level: {enum: [low, null]}",
                "Person:",
                "  type: object",
                "  required: [address, level]",
                "  properties:",
                $$"    address: {$ref: '#/components/schemas/Address'}",
                $$"    level: {$ref: '#/components/schemas/Level'}",
                $$"    history: {type: array, items: {$ref: '#/components/schemas/Address'}}",
            ),
        )
        val lines = responses("'200': {description: ok, content: $content}") + components
        val answer = """{"address":null,"level":null,"history":[null]}"""

        AnsweredCall.results(lines, listOf(answer)).single() shouldContain
            "Ok(body=PetstorePerson(address=null, level=null, history=[null])"
    }
})
