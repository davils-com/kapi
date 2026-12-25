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

import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.asyncapi.fixture.Compiler
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.asyncapi.fixture.routesOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.kotlinTextOf
import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.operation.SchemeUse
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val CHANNEL: String = $$"channel: {$ref: '#/channels/feed'}"

private const val TENANT: String = "tenant"

private const val BASIC: String = "basic"

private const val CERT: String = "cert"

private const val USER: String = "user"

private fun required(vararg schemes: String): String {
    val references = schemes.joinToString { scheme -> $$"{$ref: '#/components/securitySchemes/$$scheme'}" }
    return "security: [$references]"
}

private suspend fun generated(server: String, operation: String, other: String = server): Generation {
    val lines = listOf(
        "asyncapi: 3.0.0",
        "info: {title: Feed, version: '1'}",
        "defaultContentType: application/json",
        "servers:",
        "  live: {host: example.com, protocol: wss, $server}",
        "  spare: {host: spare.example.com, protocol: wss, $other}",
        "channels: {feed: {address: /feed, messages: {note: {payload: {type: string}}}}}",
        "operations: {take: {action: receive, $CHANNEL, $operation}}",
        "components:",
        "  operationTraits: {guarded: {${required(USER)}}}",
        "  securitySchemes:",
        "    tenant: {type: httpApiKey, name: X-Tenant, in: header}",
        "    spare: {type: httpApiKey, name: X-Spare, in: header}",
        "    user: {type: http, scheme: bearer}",
        "    basic: {type: http, scheme: basic}",
        "    cert: {type: X509}",
    )
    return generationOf(name = "feed.yaml", text = lines.joinToString("\n"))
}

private suspend fun demanded(server: String, operation: String): List<List<String>> {
    val generation = generated(server, operation).shouldBeInstanceOf<Generation.Generated>()
    generation.diagnostics.shouldBeEmpty()
    val compilation = Compiler.compile(generation.files)
    compilation.messages shouldBe ""
    return compilation.loaded("com.example.feed.server.FeedRoutes") { type ->
        val security = routesOf(type).channels.flatMap(ChannelEndpoint<*, *>::security)
        security.map { alternative -> alternative.map(SchemeUse::scheme) }
    }
}

class HandshakeSecurityTest : FunSpec({
    test("a route demands the security of its server and that of its operation") {
        demanded(server = required(TENANT), operation = required(USER)) shouldBe listOf(listOf(TENANT, USER))
        demanded(server = required(TENANT, CERT), operation = required(USER, BASIC)) shouldBe listOf(
            listOf(TENANT, USER),
            listOf(TENANT, BASIC),
            listOf(CERT, USER),
            listOf(CERT, BASIC),
        )
    }

    test("a route demands the security of one level when the other has none") {
        demanded(server = required(TENANT), operation = "summary: s") shouldBe listOf(listOf(TENANT))
        demanded(server = "description: d", operation = required(USER)) shouldBe listOf(listOf(USER))
        demanded(server = required(USER), operation = required(USER)) shouldBe listOf(listOf(USER))
    }

    test("the security of a trait of the operation counts like its own") {
        val traits = $$"traits: [{$ref: '#/components/operationTraits/guarded'}]"

        demanded(server = required(TENANT), operation = traits) shouldBe listOf(listOf(TENANT, USER))
    }

    test("a client presents both credentials") {
        val text = kotlinTextOf(generated(server = required(TENANT), operation = required(USER)))

        text shouldContain """security(listOf(SecurityUse("tenant", CredentialPlacement.Header("X-Tenant")), """ +
            """SecurityUse("user", CredentialPlacement.Bearer)))"""
    }

    test("servers that demand different security are refused even if the operation has its own") {
        val mixed = generated(server = required(TENANT), operation = required(USER), other = required("spare"))
        val partly = generated(server = required(TENANT), operation = required(USER), other = "description: d")

        mixed.shouldBeInstanceOf<Generation.Refused>()
        mixed.codes() shouldBe listOf(GenerationCodes.SECURITY_MIXED)
        partly.codes() shouldBe listOf(GenerationCodes.SECURITY_MIXED)
    }
})
