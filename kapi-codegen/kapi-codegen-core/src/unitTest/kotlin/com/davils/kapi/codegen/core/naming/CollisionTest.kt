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

package com.davils.kapi.codegen.core.naming

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.asyncapi.GenerationCodes
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.TAKEN
import com.davils.kapi.codegen.core.fixture.clientFilesOf
import com.davils.kapi.codegen.core.fixture.clientGenerationOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.hookGenerationOf
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.serverOf
import com.davils.kapi.codegen.core.options.Artifact
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val TAGGED: String = "{type: object, required: [kind], properties: {kind: {type: string}}}"

private const val PET: String =
    $$"Pet: {oneOf: [{$ref: '#/components/schemas/Cat'}], discriminator: {propertyName: kind}}"

private const val NAME: String = "{name: a, in: query, schema: {type: string}}"

private const val EVENTS: String = "content: {text/event-stream: {schema: {type: string}}}"

private val colliding: Map<String, List<String>> = mapOf(
    "the serializer of a union and a schema" to
        schemas(listOf(PET, "Cat: $TAGGED", "PetSerializer: {type: object, properties: {a: {type: string}}}")),
    "an entry and the list of every entry of an enumeration" to
        schemas(listOf("Size: {type: string, enum: [a, b], x-enum-varnames: [A, entries]}")),
    "an operation and a function of every class" to get("operationId: toString"),
    "two groups that differ in the case of a letter" to paths(
        "/a: {get: {operationId: a, tags: [PetStore], $OK}}",
        "/b: {get: {operationId: b, tags: [Petstore], $OK}}",
    ),
)

private fun hooks(more: String = ""): List<String> = listOf(
    "webhooks:",
    "  invoice-paid: {post: {operationId: onInvoicePaid, $TAKEN}}",
    "  invoice_paid: {post: {operationId: onLegacyInvoicePaid$more, $TAKEN}}",
)

private fun channels(first: String, second: String): String = listOf(
    "asyncapi: 3.0.0",
    "info: {title: T, version: '1'}",
    "defaultContentType: application/json",
    "servers: {live: {host: example.com, protocol: wss}}",
    "channels: {$first, $second}",
    "operations:",
    $$"  one: {action: receive, channel: {$ref: '#/channels/$${first.substringBefore(':')}'}}",
    $$"  two: {action: receive, channel: {$ref: '#/channels/$${second.substringBefore(':')}'}}",
).joinToString("\n")

private fun channel(name: String, address: String): String {
    val parameters = "{${address.substringAfter('{', "").substringBefore('}')}: {}}".takeIf { "{" in address } ?: "{}"
    return "$name: {address: '$address', parameters: $parameters, messages: {note: {payload: {type: string}}}}"
}

private suspend fun generated(channels: Pair<String, String>, side: Artifact): Generation {
    val text = channels(first = channels.first, second = channels.second)
    return generationOf(name = "t.yaml", text = text) { artifacts = setOf(Artifact.Models, side) }
}

class CollisionTest : FunSpec({
    colliding.forEach { [what, lines] ->
        test("is reported between $what") {
            clientGenerationOf(lines).codes() shouldBe listOf(CodegenCodes.NAME_COLLISION)
        }
    }

    test("is none between groups with the same name, or an operation that overloads a function of every class") {
        val lines = paths(
            "/a: {get: {operationId: toString, tags: [Pets], parameters: [$NAME], $OK}}",
            "/b: {get: {operationId: b, tags: [pets], $OK}}",
        )

        clientGenerationOf(lines).diagnostics.shouldBeEmpty()
        clientFilesOf(lines).filter { path -> "client/" in path } shouldBe listOf("client/PetstorePetsClient.kt")
    }

    test("is avoided between a header and the items of a stream") {
        val lines = responses("'200': {description: ok, headers: {Items: {schema: {type: string}}}, $EVENTS}")

        serverOf(lines, "PetstoreListPetsResponse") shouldContain "public val itemsHeader: String?"
    }

    test("is reported for two webhooks that become one path, unless each has a group of its own") {
        val refused = hookGenerationOf(hooks())

        refused.codes() shouldBe listOf(CodegenCodes.NAME_COLLISION)
        refused.diagnostics.single().message shouldContain "becomes POST /invoicePaid"
        hookGenerationOf(hooks(", x-kapi-group: Legacy")).shouldBeInstanceOf<Generation.Generated>()
    }

    test("is reported for two channels whose files differ only in the case of a letter") {
        val channels = channel(name = "fooBar", address = "/a") to channel(name = "foobar", address = "/b")
        val generation = generated(channels, Artifact.Client)

        generation.codes() shouldBe listOf(GenerationCodes.NAME_COLLISION)
    }

    listOf("/events" to "/events", "/rooms/{id}" to "/rooms/{room}").forEach { [first, second] ->
        test("is reported for two channels a server cannot tell apart: $first and $second") {
            val channels = channel(name = "alpha", address = first) to channel(name = "beta", address = second)

            generated(channels, Artifact.Server).codes() shouldBe listOf(GenerationCodes.CHANNEL_ADDRESS)
            generated(channels, Artifact.Client).diagnostics.shouldBeEmpty()
        }
    }
})
