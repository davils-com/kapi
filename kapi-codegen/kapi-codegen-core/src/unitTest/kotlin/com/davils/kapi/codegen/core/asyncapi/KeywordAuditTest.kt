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
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.codes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val SERVER: String = "/servers/live"

private const val CHANNEL: String = "/channels/feed"

private const val OPERATION: String = "/operations/take"

private const val LIMIT: String = "x-kapi-rate-limit: {requests: 1, period: PT1H, per: address}"

private val places: Map<String, String> = mapOf(
    SERVER to "x-kapi-timeout: PT1S",
    CHANNEL to "x-kapi-ignore: true",
    "$CHANNEL/messages/note" to "x-kapi-criticality: critical",
    OPERATION to LIMIT,
    "$CHANNEL/bindings/ws/query/properties/last" to "x-kapi-sensitive: true",
)

private fun lines(at: String = "", keyword: String = ""): List<String> {
    fun extra(place: String): String = ", $keyword".takeIf { place == at }.orEmpty()
    val last = "last: {type: string${extra("$CHANNEL/bindings/ws/query/properties/last")}}"
    val shared = $$"shared: {$ref: '#/components/schemas/Shared'}"
    val query = "{type: object, properties: {$last, $shared}}"
    val note = "{payload: {type: string}${extra("$CHANNEL/messages/note")}}"
    return listOf(
        "asyncapi: 3.0.0",
        "info: {title: Feed, version: '1'}",
        "defaultContentType: application/json",
        "servers: {live: {host: example.com, protocol: wss${extra(SERVER)}}}",
        "channels:",
        "  feed: {address: /feed, messages: {note: $note}, bindings: {ws: {query: $query}}${extra(CHANNEL)}}",
        "operations:",
        $$"  take: {action: receive, channel: {$ref: '#/channels/feed'}$${extra(OPERATION)}}",
        "components: {schemas: {Shared: {type: string, x-kapi-sensitive: true}}}",
    )
}

private suspend fun generated(at: String = "", keyword: String = ""): Generation =
    generationOf(name = "feed.yaml", text = lines(at, keyword).joinToString("\n"))

class KeywordAuditTest : FunSpec({
    places.forEach { [place, keyword] ->
        test("a keyword without an effect is refused where it stands: $place") {
            val generation = generated(at = place, keyword = keyword)
            val found = generation.diagnostics.map { diagnostic -> diagnostic.location?.run { pointer.text } }

            generation.codes() shouldBe listOf(CodegenCodes.EXTENSION_SITE)
            found shouldBe listOf("$place/" + keyword.substringBefore(':'))
        }

        test("a typo is refused where it stands: $place") {
            val generation = generated(at = place, keyword = "x-kapi-ratelimt: 1")

            generation.codes() shouldBe listOf(CodegenCodes.EXTENSION_UNKNOWN)
        }
    }

    test("a keyword of a schema that is referenced belongs to the schema") {
        generated().diagnostics.shouldBeEmpty()
    }

    test("an extension of another tool is left alone") {
        generated(at = OPERATION, keyword = "x-rate-limit: 1").diagnostics.shouldBeEmpty()
    }
})
