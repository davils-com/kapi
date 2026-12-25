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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.get
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.petstoreUri
import com.davils.kapi.spec.openapi.fixture.yamlOf
import com.davils.kapi.spec.testing.MemoryResolver
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val BODY: String = "{name: b, in: body, schema: {type: string}}"
private const val OK: String = "responses: {'200': {description: ok}}"
private const val REFERENCE: String = $$"$ref"
private const val POSTED: String = "paths: {/a: {post: "
private const val SECOND_PARAMETER: String = "parameter.duplicate /paths/~1a/post/parameters/1"
private const val DECLARED_PATHS: String = "paths:"
private const val PATHS: String = "paths"
private const val RESPONSES: String = "responses"
private const val CLOSED: String = "}}"

private val head: List<String> = listOf(SWAGGER, "info: {title: t, version: '1'}")

private fun posted(fields: String): String = "$POSTED{$OK, $fields}$CLOSED"

private fun parameterOf(parameter: String): String = posted("parameters: [$parameter]")

private suspend fun readingOf(vararg lines: String): Reading = readingOf(lines.asList())

private suspend fun readingOf(lines: List<String>): Reading {
    val text = yamlOf(head + lines)
    return OpenApi.reader().read(Source.Text(text, petstoreUri))
}

private fun Reading.places(): List<String> {
    val found = diagnostics.filterNot { diagnostic -> diagnostic.code == DiagnosticCodes.VERSION_UPGRADED }
    return found.map(::placeOf)
}

private fun placeOf(diagnostic: Diagnostic): String {
    val location = diagnostic.location.shouldNotBeNull()
    return "${diagnostic.code.value.removePrefix("openapi.")} ${location.pointer.text}"
}

class SwaggerReviewTest : FunSpec({
    context("a document of Swagger 2.0 that is wrong") {
        test("needs the type of a security scheme") {
            readingOf("paths: {}\nsecurityDefinitions: {key: {name: k, in: header}}").places() shouldBe
                listOf("security.type /components/securitySchemes/key")
        }

        test("is invalid at the place of the mistake instead of throwing") {
            val text = "{name: b, in: query, type: string}"
            val form = "{name: b, in: formData, type: string}"
            listOf(
                posted("consumes: [text/a, text/a], parameters: [$BODY]") to
                    "field.duplicate /paths/~1a/post/consumes/1",
                posted("parameters: [$form, $form]") to SECOND_PARAMETER,
                "components: {}\npaths: {}\ndefinitions: {A: {type: string}}" to "field.unknown /components",
                "servers: []\npaths: {}\nhost: example.com" to "field.unknown /servers",
                parameterOf(text.replace(oldValue = "}", newValue = ", schema: {}}")) to
                    "field.unknown /paths/~1a/post/parameters/0/schema",
                parameterOf("{name: b, in: query, type: array, items: {type: string}, style: form}") to
                    "field.unknown /paths/~1a/post/parameters/0/style",
                posted("parameters: [$BODY], requestBody: {}") to "field.unknown /paths/~1a/post/requestBody",
                posted("schemes: [http], servers: []") to "field.unknown /paths/~1a/post/servers",
                "responses: {R: {description: ok, schema: {}, content: {}}}\npaths: {}" to
                    "field.unknown /responses/R/content",
                "responses: {R: {description: ok, headers: {H: {type: string, schema: {}}}}}\npaths: {}" to
                    "field.unknown /responses/R/headers/H/schema",
            ).forEach { [document, place] ->
                withClue(document) {
                    val reading = readingOf(document).shouldBeInstanceOf<Reading.Invalid>()

                    reading.places() shouldBe listOf(place)
                }
            }
        }

        test("reports what the upgrade would leave out") {
            val form = "name: b, in: formData, type: string"
            listOf(
                parameterOf("{$form, required: 'true'}") to "field.type /paths/~1a/post/parameters/0/required",
                parameterOf("{$form, maxLenght: 1}") to "field.unknown /paths/~1a/post/parameters/0/maxLenght",
                parameterOf("{in: formData, type: string}") to "field.missing /paths/~1a/post/parameters/0",
                posted("parameters: {a: 1}") to "field.type /paths/~1a/post/parameters",
                parameterOf("$BODY, {$form}") to SECOND_PARAMETER,
                parameterOf("$BODY, $BODY") to SECOND_PARAMETER,
                posted("produces: text/a") to "field.type /paths/~1a/post/produces",
                "host: 5\npaths: {}" to "field.type /host",
                "paths: {/a: {post: []}}" to "field.type /paths/~1a/post",
                "paths: {}\nresponses: {R: {description: ok, examples: []}}" to "field.type /responses/R/examples",
                "paths: {}\nresponses: {R: {description: ok, headers: []}}" to
                    "field.type /components/responses/R/headers",
                "paths: {}\nsecurityDefinitions: {S: {type: basic, name: a}}" to
                    "field.unknown /securityDefinitions/S/name",
            ).forEach { [document, place] ->
                withClue(document) { readingOf(document).places() shouldBe listOf(place) }
            }
        }

        test("reports a wrong flag at any depth of a schema") {
            val reading = readingOf(
                "paths: {}",
                "definitions: {A: {type: object, properties: {b: {type: array, items: {x-nullable: 'true'}}}}}",
            )

            reading.places() shouldBe listOf("field.type /definitions/A/properties/b/items/x-nullable")
        }
    }

    context("the media types of an operation whose response is shared") {
        test("are those the operation produces") {
            val root = upgraded(
                "responses: {R: {description: ok, schema: {type: string}}, N: {description: none}}",
                DECLARED_PATHS,
                "  /a:",
                "    get: {produces: [text/csv], responses: {'200': {$REFERENCE: '#/responses/R'}}}",
                "    put: {produces: [text/csv], responses: {'200': {$REFERENCE: '#/responses/N'}}}",
                "    post: {responses: {'200': {$REFERENCE: '#/responses/R'}}}",
            ).root[PATHS]["/a"]

            root["get"][RESPONSES]["200"] shouldBe
                nodeOf("{description: ok, content: {text/csv: {schema: {type: string}}}}")
            root["put"][RESPONSES]["200"] shouldBe nodeOf("{$REFERENCE: '#/components/responses/N'}")
            root["post"][RESPONSES]["200"] shouldBe nodeOf("{$REFERENCE: '#/components/responses/R'}")
        }

        test("are noted as lost when the response lies in another document") {
            val upgrade = upgraded(
                "paths: {/a: {get: {produces: [text/csv], responses: {'200': {$REFERENCE: 'b.yaml#/responses/R'}}}}}",
            )

            upgrade.notes.map(Diagnostic::code) shouldBe listOf(DiagnosticCodes.UPGRADE_LOSSY)
        }
    }

    context("a reference to a parameter by its position") {
        val declaring = listOf(
            DECLARED_PATHS,
            "  /x: {post: {$OK, parameters: [$BODY, {name: second, in: query, type: string}]}}",
        )

        test("hits the same parameter after the body moved out of the list") {
            val using = "  /y: {post: {$OK, parameters: [{$REFERENCE: '#/paths/~1x/post/parameters/1'}]}}"
            val reading = readingOf(declaring + using)

            reading.codes() shouldBe listOf(DiagnosticCodes.VERSION_UPGRADED)
            val document = reading.document()
            document.targets.keys.map { it.pointer.text } shouldBe listOf("/paths/~1x/post/parameters/1")
        }

        test("is read as written when it names no position of a list") {
            val used = { pointer: String -> "  /y: {post: {$OK, parameters: [{$REFERENCE: '$pointer'}]}}" }
            val shared = "x-lists: {a: {parameters: [{name: shared, in: query, schema: {type: string}}]}}"
            val named = readingOf(declaring + used("#/paths/~1x/post/parameters/last"))
            val broken = readingOf(declaring + used("#/paths/~1x/post/parameters/%"))
            val beside = readingOf(listOf(shared) + declaring + used("#/x-lists/a/parameters/0"))

            named.codes() shouldContain DiagnosticCodes.REFERENCE_UNRESOLVED
            broken.codes() shouldContain DiagnosticCodes.REFERENCE_SYNTAX
            beside.codes() shouldBe listOf(DiagnosticCodes.VERSION_UPGRADED)
        }

        test("hits the same parameter of a path after the body moved out of its list") {
            val path = "  /z: {parameters: [$BODY, {name: second, in: query, type: string}], post: {$OK}}"
            val using = "  /y: {post: {$OK, parameters: [{$REFERENCE: '#/paths/~1z/parameters/1'}]}}"

            val document = readingOf(DECLARED_PATHS, path, using).document()

            document.targets.keys.map { it.pointer.text } shouldBe listOf("/paths/~1z/parameters/1")
        }

        test("is left alone when it names no parameter of an operation or a path") {
            val pointers = listOf("#/paths/~1x/post", "#/paths/~1x/post/parameters", "#/paths/~2", "#/paths/%zz")
            pointers.forEach { pointer ->
                withClue(pointer) {
                    val using = "  /y: {post: {$OK, parameters: [{$REFERENCE: '$pointer'}]}}"
                    val root = upgradedOf(declaring + using).root[PATHS]

                    root["/y"]["post"] shouldBe nodeOf("{$OK, parameters: [{$REFERENCE: '$pointer'}]}")
                    readingOf(declaring + using).shouldBeInstanceOf<Reading.Invalid>()
                }
            }
        }

        test("takes the body along when it names the body") {
            val using = "  /y: {post: {$OK, parameters: [{$REFERENCE: '#/paths/~1x/post/parameters/0'}]}}"
            val root = upgradedOf(declaring + using).root[PATHS]

            root["/y"]["post"]["requestBody"] shouldBe root["/x"]["post"]["requestBody"]
        }

        test("is refused from another document when it names the body") {
            val swagger = DocumentUri("memory:/api/old.yaml")
            val reader = OpenApi.reader { resolver = MemoryResolver(mapOf(swagger to yamlOf(head + declaring))) }
            val parameters = (0..1).joinToString { "{$REFERENCE: 'old.yaml#/paths/~1x/post/parameters/$it'}" }
            val lines = listOf(
                "openapi: 3.1.0",
                "info: {title: t, version: '1'}",
                "paths: {/y: {post: {$OK, parameters: [$parameters]}}}",
            )
            val reading = reader.read(Source.Text(yamlOf(lines), petstoreUri))

            reading.codes() shouldContainExactlyInAnyOrder
                listOf(DiagnosticCodes.REFERENCE_UNRESOLVED, DiagnosticCodes.VERSION_UPGRADED)
        }
    }
})
