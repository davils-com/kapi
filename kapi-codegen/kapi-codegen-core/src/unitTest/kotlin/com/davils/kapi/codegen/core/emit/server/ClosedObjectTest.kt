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
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.AnsweredCall
import com.davils.kapi.codegen.core.fixture.KotlinCompilation
import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.fixture.ServedBody
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.read
import com.davils.kapi.codegen.core.fixture.refusedOf
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.codegen.core.options.Visibility
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.problem.ProblemViolation
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration.Companion.seconds

private const val NAMED: String = """{"name":"x"}"""

private const val ADMIN: String = """{"name":"x","admin":true}"""

private const val NAME: String = "properties: {name: {type: string}}"

private const val FORBIDDEN: String = "body.admin"

private const val AGE: String = "body.age"

private const val CLOSED: String = "closed"

private const val JSON: String = "application/json"

private val components: List<String> = listOf(
    "Closed: {type: object, additionalProperties: false, required: [name], $NAME}",
    "Open: {type: object, $NAME}",
    "Loose: {type: object, additionalProperties: true, $NAME}",
    $$"List: {type: array, items: {$ref: '#/components/schemas/Closed'}}",
    $$"Owner: {type: object, properties: {pet: {$ref: '#/components/schemas/Closed'}}}",
    "Sized: {type: object, additionalProperties: false, required: [size], properties: {size: {type: integer}}}",
    $$"Either: {oneOf: [{$ref: '#/components/schemas/Closed'}, {$ref: '#/components/schemas/Sized'}]}",
    "Issued: {type: object, additionalProperties: false, properties: {id: {type: string, readOnly: true}, " +
        "unknownNames: {type: string}}}",
    $$"Extended: {allOf: [{$ref: '#/components/schemas/Closed'}], properties: {age: {type: integer}}}",
)

private fun posting(name: String, content: String): String =
    "/$name: {post: {operationId: $name, requestBody: {required: true, content: {$content}}, " +
        "responses: {'204': {description: done}}}}"

private val named: List<String> = components.map { line ->
    val name = line.substringBefore(':')
    posting(name = name.lowercase(), content = $$"$$JSON: {schema: {$ref: '#/components/schemas/$$name'}}")
}

private fun form(type: String): String =
    "$type: {schema: {type: object, additionalProperties: false, dependentRequired: {name: [age]}, " +
        "properties: {name: {type: string}, age: {type: string}, id: {type: string, readOnly: true}}}}"

private val forms: List<String> = listOf(
    posting(name = "form", content = form("application/x-www-form-urlencoded")),
    posting(name = "parts", content = form("multipart/form-data")),
)

private val document: List<String> = listOf("paths:") + (named + forms).map { line -> "  $line" } + schemas(components)

private suspend fun pathsOf(served: ServedBody, body: String): List<String> {
    val violations = served.violations(body)
    return violations.map(ProblemViolation::path)
}

private val multipart: MediaType = MediaType.parse("multipart/form-data; boundary=b")

private fun partsOf(vararg names: String): String {
    val parts = names.map { name -> """--b|Content-Disposition: form-data; name="$name"||x|""" }
    return (parts.joinToString("") + "--b--|").replace(oldValue = "|", newValue = "\r\n")
}

class ClosedObjectTest : FunSpec({
    test("a server refuses a property a closed object does not know with its path and still takes it in an open one") {
        val generation = serverGenerationOf(document)
        generation.codes() shouldBe listOf(CodegenCodes.SCHEMA_OMITTED)

        ServedBodies.of(generation) { served ->
            suspend fun pathsOf(operation: String, body: String): List<String> = pathsOf(served.at(operation), body)

            listOf(CLOSED, "open", "loose", "either").map { name -> served.at(name).accepts(NAMED) } shouldBe
                List(size = 4) { true }
            listOf("open", "loose").map { name -> served.at(name).accepts(ADMIN) } shouldBe listOf(true, true)
            pathsOf(operation = CLOSED, body = ADMIN) shouldBe listOf(FORBIDDEN)
            pathsOf(operation = CLOSED, body = """{"name":"x","a.b":1,"":2}""") shouldBe
                listOf("""body["a.b"]""", """body[""]""")
            pathsOf(operation = "list", body = "[$NAMED,$ADMIN]") shouldBe listOf("body[1].admin")
            pathsOf(operation = "owner", body = """{"pet":$ADMIN}""") shouldBe listOf("body.pet.admin")
            pathsOf(operation = "either", body = """{"size":1,"admin":true}""") shouldBe listOf(FORBIDDEN)
            pathsOf(operation = "extended", body = """{"name":"x","age":1}""") shouldBe listOf(AGE)
        }
    }

    test("a property that is only read is known, although the shape to write leaves it out") {
        ServedBodies.of(serverGenerationOf(document)) { served ->
            served.at("issued").accepts("""{"id":"1","unknownNames":"a"}""") shouldBe true
            served.at("issued").accepts("""{"no":"1"}""") shouldBe false
        }
    }

    test("a form and a multipart body refuse unknown and depending fields like JSON") {
        ServedBodies.of(serverGenerationOf(document)) { served ->
            val form = served.at("form", MediaType.FormUrlEncoded)
            val parts = served.at(operation = "parts", mediaType = multipart)

            form.accepts("name=a&age=1&id=2") shouldBe true
            pathsOf(form, "name=a&age=1&admin=1") shouldBe listOf(FORBIDDEN)
            pathsOf(form, "name=a") shouldBe listOf(AGE)
            parts.accepts(partsOf("name", "age", "id")) shouldBe true
            pathsOf(parts, partsOf("age", "admin")) shouldBe listOf(FORBIDDEN)
            pathsOf(parts, partsOf("name")) shouldBe listOf(AGE)
        }
    }

    test("the code of closed objects compiles without a warning, public and internal") {
        Visibility.entries.forEach { visible ->
            val reading = read(document)
            val generation = generator { visibility = visible }.generate(reading.document, reading.sources)
            val files = generation.shouldBeInstanceOf<Generation.Generated>().files

            KotlinCompilation.problems(files).joinToString("\n") shouldBe ""
        }
    }

    test("a client still reads an answer with an unknown property").config(timeout = 60.seconds) {
        val content = $$"{$$JSON: {schema: {$ref: '#/components/schemas/Closed'}}}"
        val lines = responses("'200': {description: ok, content: $content}") + schemas(components)

        AnsweredCall.results(lines, listOf(ADMIN)).single() shouldContain "Ok(body=PetstoreClosed(name=x)"
    }

    test("a required property that the object forbids is refused, and one that is no property is reported") {
        val forbidding = "Pet: {type: object, required: [token], additionalProperties: false, $NAME}"
        val lacking = "Pet: {type: object, required: [token], $NAME}"

        refusedOf(schemas(listOf(forbidding))).diagnostics.last().message shouldContain
            "additionalProperties that forbids the required property \"token\""
        serverGenerationOf(schemas(listOf(lacking))).codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED)
    }
})
