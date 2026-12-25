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

import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.AnsweredCall
import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.fixture.kotlinTextOf
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val MARKED: String = $$"{$ref: '#/components/schemas/Marked'}"

private const val TEXT: String = """"hidden""""

private const val SENSITIVE: String = "x-kapi-sensitive: true"

private const val IGNORED: String = "x-kapi-ignore: true"

private const val RULED: String = "in allOf with a rule"

private const val WRITTEN: String = "PetstoreUsersRequestWrite"

private const val JSON: String = "application/json"

private val single: Map<String, String> = mapOf(
    "direct" to "{type: string, MARK}",
    $$"beside $ref" to $$"{$ref: '#/components/schemas/Plain', MARK}",
    $$"target of $ref" to MARKED,
    $$"target of a chain" to $$"{$ref: '#/components/schemas/Chained'}",
    "beside allOf" to $$"{allOf: [{$ref: '#/components/schemas/Plain'}], MARK}",
    "in allOf" to "{allOf: [$MARKED]}",
    RULED to "{allOf: [$MARKED, {maxLength: 9}]}",
    "in anyOf with null" to "{anyOf: [$MARKED, {type: 'null'}]}",
    "in oneOf with null" to "{oneOf: [$MARKED, {type: 'null'}]}",
)

private val nested: Map<String, Pair<String, String>> = mapOf(
    "items of a list" to ("{type: array, items: $MARKED}" to "[$TEXT]"),
    "values of a map" to ("{type: object, additionalProperties: $MARKED}" to """{"a":$TEXT}"""),
    "items in a map" to
        ("{type: object, additionalProperties: {type: array, items: $MARKED}}" to """{"a":[$TEXT]}"""),
    "an object" to ($$"{$ref: '#/components/schemas/Secret'}" to """{"text":$TEXT}"""),
)

private fun components(mark: String): List<String> = schemas(
    listOf(
        "Plain: {type: string}",
        "Marked: {type: string, $mark}",
        "Chained: $MARKED",
        "Secret: {type: object, properties: {text: {type: string}}, $mark}",
    ),
)

private fun posting(rows: Collection<String>, mark: String, mediaType: String = JSON): List<String> {
    val marked = rows.map { row -> row.replace(oldValue = "MARK", newValue = mark) }
    val values = marked.withIndex().map { [index, row] -> "value$index: $row" }
    val properties = listOf("open: {type: string}") + values
    val schema = "{type: object, properties: {${properties.joinToString()}}}"
    val content = "requestBody: {required: true, content: {$mediaType: {schema: $schema}}}"
    val operation = "/users: {post: {operationId: users, $content, responses: {'204': {description: done}}}}"
    return paths(operation) + components(mark)
}

private fun bodyOf(values: Collection<String>): String {
    val fields = values.withIndex().map { [index, value] -> """"value$index":$value""" }
    return (listOf(""""open":"seen"""") + fields).joinToString(separator = ",", prefix = "{", postfix = "}")
}

private suspend fun shown(lines: List<String>, body: String, mediaType: MediaType = MediaType.Json): String {
    val generation = serverGenerationOf(lines)
    generation.diagnostics.shouldBeEmpty()
    return ServedBodies.of(generation) { served ->
        served.at("users", mediaType).accepts(body) shouldBe true
        served.received.toString()
    }
}

class MarkedSchemaTest : FunSpec({
    context("a value marked as sensitive") {
        test("is masked in its model wherever the mark stands") {
            val rows = single.mapValues { [_, schema] -> schema to TEXT } + nested
            val lines = posting(rows.values.map { [schema, _] -> schema }, SENSITIVE)

            val text = shown(lines, bodyOf(rows.values.map { [_, value] -> value }))

            text shouldContain "open=seen"
            rows.keys.forEachIndexed { index, place -> withClue(place) { text shouldContain "value$index=****" } }
        }

        test("is masked in the result of a client and in that of a service") {
            val bodies = mapOf(
                MARKED to TEXT,
                "{type: array, items: $MARKED}" to "[$TEXT]",
                $$"{$ref: '#/components/schemas/Secret'}" to """{"text":$TEXT}""",
            )
            bodies.forEach { [schema, answer] ->
                val lines = responses("'200': {description: ok, content: {$JSON: {schema: $schema}}}") +
                    components(SENSITIVE)

                AnsweredCall.results(lines, listOf(answer)).single() shouldContain "Ok(body=****, headers="
                kotlinTextOf(serverGenerationOf(lines)) shouldContain """"Ok(" + "body=" + "****" + ")""""
            }
        }

        test("is masked in the message of a channel") {
            val lines = listOf(
                "asyncapi: 3.0.0",
                "info: {title: Feed, version: '1'}",
                "defaultContentType: $JSON",
                "servers: {live: {host: example.com, protocol: wss}}",
                "channels:",
                "  feed:",
                "    address: /feed",
                "    messages:",
                "      a: {payload: {type: object, required: [type], properties: {type: {const: a}}, $SENSITIVE}}",
                "      b: {payload: {type: object, required: [type], properties: {type: {const: b}}}}",
                "operations:",
                $$"  take: {action: receive, channel: {$ref: '#/channels/feed'}}",
            )
            val text = kotlinTextOf(generationOf(name = "feed.yaml", text = lines.joinToString("\n")))

            text shouldContain """= "A(" + "****" + ")""""
            text shouldContain """= "B(" + payload + ")""""
        }
    }

    context("a value that is only read or ignored") {
        listOf("readOnly: true", IGNORED).forEach { mark ->
            test("does not reach the service with $mark wherever the mark stands") {
                val rows = single.filterKeys { place -> mark != IGNORED || place != RULED }
                val form = rows.values.withIndex().joinToString("&") { [index, _] -> "value$index=hidden" }

                val json = shown(posting(rows.values, mark), bodyOf(rows.values.map { TEXT }))
                val fields = shown(
                    lines = posting(rows = rows.values, mark = mark, mediaType = MediaType.FormUrlEncoded.essence),
                    body = "open=seen&$form",
                    mediaType = MediaType.FormUrlEncoded,
                )

                listOf(json, fields).forEach { text ->
                    text shouldContain "seen"
                    text shouldNotContain "hidden"
                }
            }
        }
    }

    context("a value that is only written") {
        test("is in the model to write alone wherever the mark stands") {
            val text = kotlinTextOf(serverGenerationOf(posting(single.values, "writeOnly: true")))
            val classes = text.split("public class ")

            single.keys.forEachIndexed { index, place ->
                val holding = classes.filter { kotlin -> "val value$index" in kotlin }
                withClue(place) { holding.map { kotlin -> kotlin.substringBefore('(') } shouldBe listOf(WRITTEN) }
            }
        }
    }
})
