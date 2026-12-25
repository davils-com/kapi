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

import com.davils.kapi.codegen.core.Codegen
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.kotlinTextOf
import com.davils.kapi.spec.asyncapi.AsyncApi
import com.davils.kapi.spec.asyncapi.Reading
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.testing.MemoryResolver
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private val lines: List<String> = listOf(
    "asyncapi: 3.0.0",
    "info: {title: Shelter, version: 1.0.0}",
    "defaultContentType: application/json",
    "servers: {main: {host: shelter.example.com, protocol: wss}}",
    "channels:",
    "  intake:",
    "    address: /intake",
    "    messages:",
    "      arrived:",
    "        payload:",
    "          schemaFormat: application/vnd.oai.openapi;version=3.0.0",
    "          schema:",
    "            type: object",
    "            required: [animal]",
    $$"            properties: {animal: {$ref: '#/components/messages/kept/payload/schema/properties/animal'}}",
    "operations:",
    $$"  receiveArrived: {action: receive, channel: {$ref: '#/channels/intake'}}",
    "components:",
    "  messages:",
    "    kept:",
    "      payload:",
    "        schemaFormat: application/vnd.oai.openapi;version=3.0.0",
    "        schema:",
    "          type: object",
    "          properties:",
    "            animal:",
    "              type: object",
    "              required: [chip, age]",
    "              properties:",
    "                chip: {type: string, nullable: true}",
    "                age: {type: integer, minimum: 0, exclusiveMinimum: true}",
)

class ReferencedFormatTest : FunSpec({
    test("a schema of OpenAPI 3.0 keeps its nullable and its exclusive limits behind a reference") {
        val generation = generationOf(name = "shelter.yaml", text = lines.joinToString("\n"))
        generation.diagnostics.shouldBeEmpty()

        val text = kotlinTextOf(generation)

        text shouldContain "val chip: String?,"
        text shouldContain """if (age <= 0L) fail(::age, "must be greater than 0""""
    }

    test("a payload of another document names that document as its origin") {
        val foreign = DocumentUri("file:///specs/shared.yaml")
        val money = "Money: {type: object, properties: {amount: {type: integer}}}"
        val text = listOf(
            "asyncapi: 3.0.0",
            "info: {title: Shop, version: 1.0.0}",
            "defaultContentType: application/json",
            "servers: {main: {host: shop.example.com, protocol: wss}}",
            "channels:",
            $$"  prices: {address: /prices, messages: {paid: {payload: {$ref: 'shared.yaml#/schemas/Money'}}}}",
            $$"operations: {take: {action: receive, channel: {$ref: '#/channels/prices'}}}",
        ).joinToString("\n")
        val reader = AsyncApi.reader { resolver = MemoryResolver(mapOf(foreign to "schemas: {$money}\n")) }
        val reading = reader.read(Source.Text(text, DocumentUri("file:///specs/shop.yaml")))
        val read = reading.shouldBeInstanceOf<Reading.Read>()
        val generator = Codegen.asyncApi {
            packageName = "com.example.shop"
            apiName = "Shop"
        }

        kotlinTextOf(generator.generate(read.document, read.sources)) shouldContain
            """from = "shared.yaml#/schemas/Money""""
    }
})
