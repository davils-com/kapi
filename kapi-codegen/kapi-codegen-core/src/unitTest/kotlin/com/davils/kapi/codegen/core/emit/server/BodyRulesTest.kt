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
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.hookGenerationOf
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.codegen.core.fixture.webhook
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.problem.ProblemViolation
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

private const val PET: String = """{"type":"object","required":["name"],"properties":{
    "name":{"type":"string","pattern":"^[a-z]+$","maxLength":4},"age":{"type":"integer","minimum":0}}}"""

private const val CAT: String = """{"type":"object","required":["lives"],"properties":{
    "lives":{"type":"integer","maximum":9}}}"""

private const val BYTES: String = "application/octet-stream"

private const val FIRST: String = "first=a"

private const val REX: String = """{"name":"rex","age":1}"""

private const val BAD: String = """{"name":"<b>","age":-1}"""

private val schemas: Map<String, String> = mapOf(
    "Pet" to PET,
    "Cat" to CAT,
    "Pets" to $$"""{"type":"array","minItems":1,"maxItems":2,"items":{"$ref":"#/components/schemas/Pet"}}""",
    "Tags" to """{"type":"array","uniqueItems":true,"items":{"type":"string","minLength":2,"pattern":"^t"}}""",
    "Table" to """{"type":"array","items":{"type":"array","maxItems":1,"items":{"type":"integer","multipleOf":3}}}""",
    "ByKey" to $$"""{"type":"object","maxProperties":2,"additionalProperties":{"$ref":"#/components/schemas/Pet"}}""",
    "Counts" to """{"type":"object","minProperties":1,"additionalProperties":{"type":"integer","maximum":3}}""",
    "Word" to """{"type":"string","maxLength":3,"pattern":"^[a-z]*$"}""",
    "Amount" to """{"type":"integer","minimum":1,"exclusiveMaximum":10}""",
    "Share" to """{"type":"number","multipleOf":0.5,"minimum":0}""",
    "Fixed" to """{"type":"string","const":"on"}""",
    "Kind" to """{"type":"string","enum":["cat","dog"]}""",
    "Kinds" to $$"""{"type":"array","items":{"$ref":"#/components/schemas/Kind"}}""",
    "Either" to $$"""{"oneOf":[{"$ref":"#/components/schemas/Pet"},{"$ref":"#/components/schemas/Cat"}]}""",
    "Eithers" to $$"""{"type":"array","items":{"$ref":"#/components/schemas/Either"}}""",
)

private val bodies: Map<String, List<String>> = mapOf(
    "Pet" to listOf(REX, BAD, "{}", """{"name":"toolong"}"""),
    "Pets" to listOf("[$REX]", "[]", "[$BAD]", "[$REX,$BAD]", "[$REX,$REX,$REX]", REX),
    "Tags" to listOf("""["ta","tb"]""", """["ta","ta"]""", """["t"]""", """["xa"]""", "[]"),
    "Table" to listOf("[[3],[6]]", "[[3,6]]", "[[4]]", "[[]]"),
    "ByKey" to listOf("""{"a":$REX}""", """{"a":$BAD}""", """{"a":$REX,"b":$REX,"c":$REX}""", "{}"),
    "Counts" to listOf("""{"a":3}""", """{"a":4}""", "{}"),
    "Word" to listOf(""""abc"""", """"abcd"""", """"AB"""", "1"),
    "Amount" to listOf("1", "9", "0", "10", "-1000000"),
    "Share" to listOf("0.5", "0.3", "-0.5", "2"),
    "Fixed" to listOf(""""on"""", """"off""""),
    "Kind" to listOf(""""cat"""", """"tiger""""),
    "Kinds" to listOf("""["cat","dog"]""", """["cat","tiger"]"""),
    "Either" to listOf(REX, BAD, """{"lives":9}""", """{"lives":10}""", "{}"),
    "Eithers" to listOf("[$REX]", "[$BAD]", """[{"lives":9},{"lives":10}]"""),
)

private fun posting(operation: Pair<String, String>): String {
    val [name, content] = operation
    val body = "requestBody: {required: true, content: {$content}}"
    return "/$name: {post: {operationId: $name, $body, responses: {'204': {description: done}}}}"
}

private fun form(vararg fields: String): String =
    "{schema: {type: object, required: [first], properties: {${fields.joinToString()}}}}"

private val form: String = form(
    "first: {type: array, minItems: 1, maxItems: 2, items: {type: string, maxLength: 3}}",
    "kinds: {type: array, uniqueItems: true, items: {enum: [cat, dog]}}",
)

private val files: String = form(
    "first: {type: array, minItems: 1, maxItems: 2, items: {type: string, format: binary, maxLength: 3}}",
    "cover: {type: string, format: binary, maxLength: 2}",
)

private val others: List<String> = paths(
    posting("form" to "application/x-www-form-urlencoded: $form"),
    posting("files" to "multipart/form-data: $files"),
    posting("text" to "text/plain: {schema: {type: string, maxLength: 3, pattern: '^[a-zé]*$'}}"),
    posting("bytes" to "$BYTES: {schema: {type: string, format: binary, minLength: 2, maxLength: 3}}"),
)

private val multipart: MediaType = MediaType.parse("multipart/form-data; boundary=b")

private fun partsOf(vararg files: String): String {
    val parts = files.map { file ->
        val [name, content] = file.split('=')
        """--b|Content-Disposition: form-data; name="$name"; filename="f"||$content|"""
    }
    return (parts.joinToString("") + "--b--|").replace(oldValue = "|", newValue = "\r\n")
}

class BodyRulesTest : FunSpec({
    test("a server refuses of every form of a body what the validator of JSON Schema refuses") {
        val document = BodyDocument(schemas)
        val generation = document.generation()
        generation.codes() shouldBe emptyList()

        ServedBodies.of(generation) { served ->
            bodies.forEach { [name, texts] ->
                val schema = document.schemaOf(name)
                texts.forEach { text ->
                    val isValid = schema.validate(Json.parseToJsonElement(text)).isValid
                    withClue("$name $text") {
                        served.at("named$name").accepts(text) shouldBe isValid
                        served.at("inline$name").accepts(text) shouldBe isValid
                    }
                }
            }
        }
    }

    test("a violation names the item or the entry it is in") {
        ServedBodies.of(BodyDocument(schemas).generation()) { served ->
            val inList = served.at("namedPets").violations("[$REX,$BAD]")
            val inMap = served.at("namedByKey").violations("""{"a":$BAD}""")
            val inTable = served.at("namedTable").violations("[[3],[4]]")

            inList.map(ProblemViolation::path) shouldBe listOf("body[1].name", "body[1].age")
            inMap.map(ProblemViolation::path) shouldBe listOf("""body["a"].name""", """body["a"].age""")
            inTable.map(ProblemViolation::path) shouldBe listOf("body[1][0]")
        }
    }

    test("a server checks the lists of a form, the files of a multipart body, a text and bytes") {
        val generation = serverGenerationOf(others)
        generation.codes() shouldBe emptyList()

        ServedBodies.of(generation) { served ->
            val fields = served.at("form", MediaType.FormUrlEncoded)
            val parts = served.at("files", multipart)
            val text = served.at("text", MediaType.TextPlain)
            val bytes = served.at("bytes", MediaType.OctetStream)

            listOf(FIRST, "first=abcd", "kinds=cat", "first=a&first=b&first=c", "first=a&kinds=tiger")
                .map { body -> fields.accepts(body) } shouldBe listOf(true, false, false, false, false)
            listOf(
                partsOf("first=abc", "cover=ab"),
                partsOf("first=abcd"),
                partsOf(FIRST, "cover=abc"),
                partsOf(FIRST, "first=b", "first=c"),
                partsOf("cover=ab"),
            ).map { body -> parts.accepts(body) } shouldBe listOf(true, false, false, false, false)
            listOf("abc", "éé", "abcd", "AB").map { body -> text.accepts(body) } shouldBe
                listOf(true, true, false, false)
            listOf("ab", "abcd", "a", "éé").map { body -> bytes.accepts(body) } shouldBe
                listOf(true, false, false, false)
        }
    }

    test("a receiver of webhooks checks a list like a server") {
        val lines = webhook(
            key = "changed",
            "operationId: changed",
            "requestBody: {required: true, content: {application/json: {schema: {type: array, maxItems: 1}}}}",
        )

        ServedBodies.of(hookGenerationOf(lines), group = "PetstoreWebhooks", kind = "Receiver") { served ->
            listOf("[1]", "[1,2]").map { body -> served.at("changed").accepts(body) } shouldBe listOf(true, false)
        }
    }

    test("what the checks of a text or of bytes leave out is reported") {
        val generation = serverGenerationOf(
            paths(
                posting("one" to "text/plain: {schema: {type: integer, minimum: 1}}"),
                posting("two" to "application/pdf: {schema: {type: string, pattern: '^x'}}"),
                posting("three" to "text/csv: {x-kapi-stream: bytes, schema: {type: string, maxLength: 3}}"),
            ),
        )

        generation.diagnostics.map { found -> found.message.substringAfterLast(' ') }.sorted() shouldBe
            listOf("maxLength", "minimum", "pattern", "type")
    }
})
