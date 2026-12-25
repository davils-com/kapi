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

package com.davils.kapi.codegen.core.asyncapi

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.asyncapi.fixture.Compiler
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.asyncapi.fixture.routesOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kapi.runtime.server.request.Request
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val ROUTES: String = "com.example.feed.server.FeedRoutes"

private const val REQUIRED: String = "count=1"

private const val HEADER: String = "X-Trace"

private const val BAD_REQUEST: Int = 400

private const val HUGE: Int = 400

private val rules: List<String> = listOf(
    "count: {type: integer, minimum: 1, maximum: 9}",
    "step: {type: integer, multipleOf: 3}",
    "share: {type: number, exclusiveMinimum: 0, exclusiveMaximum: 1}",
    "level: {type: integer, enum: [1, 2]}",
    "fixed: {type: number, const: 1.5}",
    "word: {type: string, minLength: 2, maxLength: 3, pattern: '^[a-z]*$'}",
    "kind: {type: string, enum: [cat, dog]}",
    "port: {type: integer, format: uint16}",
)

private val unfitting: List<String> = listOf(
    "level: {type: integer, enum: [1, x]}",
    "level: {type: integer, const: 1.5}",
    "share: {type: number, enum: [a]}",
    "kind: {type: string, enum: [cat, 1]}",
    "fast: {type: boolean, const: 'true'}",
)

private suspend fun generated(query: List<String>): Generation {
    val headers = "{type: object, properties: {$HEADER: {type: string, maxLength: 3}}}"
    val lines = listOf(
        "asyncapi: 3.0.0",
        "info: {title: Feed, version: '1'}",
        "defaultContentType: application/json",
        "servers: {live: {host: example.com, protocol: wss}}",
        "channels:",
        "  feed:",
        "    address: /feed",
        "    messages: {note: {payload: {type: string}}}",
        "    bindings:",
        "      ws:",
        "        headers: $headers",
        "        query:",
        "          type: object",
        "          required: [count]",
        "          properties:",
    )
    val operations = listOf("operations:", $$"  take: {action: receive, channel: {$ref: '#/channels/feed'}}")
    val text = lines + query.map { line -> "            $line" } + operations
    return generationOf(name = "feed.yaml", text = text.joinToString("\n"))
}

private suspend fun admitted(routes: Routes, query: String, trace: String? = null): Boolean {
    val endpoint = routes.channels.single()
    val request = Request.of(operation = endpoint.name, method = "GET", path = endpoint.path) {
        rawQuery = query
        trace?.let { value -> header(HEADER, value) }
    }
    val refusal = endpoint.admission(request)
    if (refusal != null) refusal.status shouldBe BAD_REQUEST
    return refusal == null
}

class HandshakeRulesTest : FunSpec({
    test("a server refuses a handshake whose query or header breaks the rules of its schema") {
        val generation = generated(rules).shouldBeInstanceOf<Generation.Generated>()
        generation.diagnostics.shouldBeEmpty()
        val compilation = Compiler.compile(generation.files)
        compilation.messages shouldBe ""

        compilation.loaded(ROUTES) { type ->
            val routes = routesOf(type)
            val kept = listOf("step=6", "share=0.5", "level=2", "fixed=1.5", "word=abc", "kind=dog", "port=65535")
            val broken = listOf(
                "step=4", "share=0", "share=1", "share=NaN", "level=3", "fixed=2",
                "word=a", "word=abcd", "word=AB", "kind=cow", "port=-1", "port=65536",
            )

            listOf("count=1", "count=9", "count=0", "count=10", "count=-1000000", "count=x", "")
                .map { query -> admitted(routes, query) } shouldBe
                listOf(true, true, false, false, false, false, false)
            kept.forEach { query -> withClue(query) { admitted(routes, "$REQUIRED&$query") shouldBe true } }
            broken.forEach { query -> withClue(query) { admitted(routes, "$REQUIRED&$query") shouldBe false } }
            listOf("abc", "abcd").map { trace -> admitted(routes, REQUIRED, trace) } shouldBe listOf(true, false)
        }
    }

    test("a rule of a handshake that the server does not check is reported") {
        val unchecked = listOf("count: {type: integer, not: {const: 3}}", "word: {type: string, minimum: 1}")
        val generation = generated(unchecked)

        generation.codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED, CodegenCodes.SCHEMA_UNCHECKED)
        generated(listOf("id: {type: string, format: uuid}")).codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED)
    }

    unfitting.forEach { parameter ->
        test("values that do not fit the type of a parameter are reported, not compared: $parameter") {
            val generation = generated(listOf(parameter)).shouldBeInstanceOf<Generation.Generated>()

            generation.codes() shouldBe listOf(CodegenCodes.SCHEMA_UNCHECKED)
            generation.diagnostics.single().message shouldContain "of values that do not fit its type"
        }
    }

    test("a flag is only what its constant says") {
        val generation = generated(listOf("fast: {type: boolean, const: true}"))
        generation.diagnostics.shouldBeEmpty()

        Compiler.compile(generation.shouldBeInstanceOf<Generation.Generated>().files).loaded(ROUTES) { type ->
            val routes = routesOf(type)

            listOf("fast=true", "fast=false").map { query -> admitted(routes, query) } shouldBe listOf(true, false)
        }
    }

    test("a parameter that is any value or no schema has no Kotlin type") {
        generated(listOf("any: true")).codes() shouldBe listOf(GenerationCodes.HANDSHAKE_UNSUPPORTED)
    }

    test("a pattern of a handshake that cannot run in linear time is refused where the parameter is") {
        val generation = generated(listOf("word: {type: string, pattern: '(?=x)y'}"))
        val finding = generation.diagnostics.single()

        finding.code shouldBe GenerationCodes.HANDSHAKE_UNSUPPORTED
        finding.message shouldContain "a lookaround cannot run in the linear engine"
        val location = finding.location.shouldNotBeNull()
        location.pointer.toString() shouldBe "/channels/feed/bindings/ws/query/properties/word"
    }

    test("a limit of a handshake that no Double holds is refused") {
        val huge = "9".repeat(HUGE)

        generated(listOf("share: {type: number, maximum: $huge}")).codes() shouldBe
            listOf(GenerationCodes.HANDSHAKE_UNSUPPORTED)
    }
})
