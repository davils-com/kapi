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

package com.davils.kapi.spec.openapi.overlay

import com.davils.kaml.core.node.get
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.upgrade.nodeOf
import com.davils.kapi.spec.openapi.upgrade.nodeOfLines
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith

private const val TARGET_INFO: String = "  - target: $.info"

private const val PATHS: String = "paths"

private const val PETS: String = "/pets"

private const val ADMIN: String = "/admin"

private const val TITLE: String = "title"

private const val REMOVE: String = "    remove: true"

private val document: List<String> = listOf(
    "info: {title: Petstore, version: 1.0.0, contact: {name: Team, email: team@example.com}}",
    "tags: [{name: a}, {name: b}, {name: c}]",
    "paths:",
    "  /pets:",
    "    get: {operationId: list, summary: List, tags: [a]}",
    "    post: {operationId: create, summary: Create}",
)

private fun targeting(path: String): String = "  - target: \"$path\""

private fun acting(document: List<String>, vararg actions: String): Overlaid =
    overlaid(document = document, overlay = overlayHead + actions)

private fun applied(vararg actions: String) = overlaid(document, overlayHead + actions)

class OverlayApplicationTest : FunSpec({
    context("an update") {
        test("merges objects at every depth, replaces scalars and lists and adds new fields") {
            val result = applied(
                TARGET_INFO,
                "    update: {title: Pets, contact: {name: Owners, url: 'https://example.com'}, x-audience: internal}",
                "  - target: \"$.paths['/pets'].get\"",
                "    update: {tags: [b]}",
            )

            result.root["info"] shouldBe nodeOf(
                "title: Pets",
                "version: 1.0.0",
                "contact: {name: Owners, email: team@example.com, url: 'https://example.com'}",
                "x-audience: internal",
            )
            result.root[PATHS][PETS]["get"]["tags"] shouldBe nodeOf("[b]")
            result.diagnostics.shouldBeEmpty()
        }

        test("appends its value to a list") {
            applied("  - target: $.tags", "    update: {name: d}").root["tags"] shouldBe
                nodeOf("[{name: a}, {name: b}, {name: c}, {name: d}]")
        }

        test("changes every node a filter selects") {
            val result = applied(
                "  - target: \"$.paths['/pets'][?@.operationId == 'create']\"",
                "    update: {deprecated: true}",
            )

            result.root[PATHS][PETS]["post"]["deprecated"] shouldBe nodeOf("true")
            result.root[PATHS][PETS]["get"]["deprecated"].shouldBeNull()
        }

        test("sees what the actions before it changed") {
            val result = applied(
                TARGET_INFO,
                "    update: {x-first: 1}",
                "  - target: \"$.info['x-first']\"",
                REMOVE,
            )

            result.root["info"]["x-first"].shouldBeNull()
        }

        test("inserts nodes that name no place in the document") {
            applied(TARGET_INFO, "    update: {summary: Pets}").root["info"]["summary"]?.range.shouldBeNull()
        }

        test("replaces an object by a scalar and a scalar by an object") {
            val result = applied(TARGET_INFO, "    update: {contact: nobody, title: {text: Pets}}")

            result.root["info"]["contact"] shouldBe nodeOf("nobody")
            result.root["info"][TITLE] shouldBe nodeOf("text: Pets")
        }

        test("is left out as a whole when it takes away a place it also changes") {
            val nested = listOf("a: {k: 1, b: {c: {k: 1}}}")
            val update = listOf(targeting("$..[?@.k]"), "    update: {b: 1}")

            val result = overlaid(document = nested, overlay = overlayHead + update)

            result.codes shouldBe listOf(DiagnosticCodes.OVERLAY_UPDATE)
            result.diagnostics.single().message shouldStartWith "The action cannot change /a/b/c: "
            result.root shouldBe nodeOfLines(nested)
        }

        test("is refused for a scalar target and for a value that is no object") {
            val result = applied(
                "  - target: $.info.title",
                "    update: {text: Pets}",
                TARGET_INFO,
                "    update: Pets",
            )

            result.codes shouldBe List(2) { DiagnosticCodes.OVERLAY_UPDATE }
            result.root["info"][TITLE] shouldBe nodeOf("Petstore")
        }
    }

    context("a removal") {
        test("removes every selected node, the items of a list included") {
            val result = applied(
                "  - target: $.tags[0,2]",
                REMOVE,
                "  - target: $.info.contact",
                REMOVE,
            )

            result.root["tags"] shouldBe nodeOf("[{name: b}]")
            result.root["info"]["contact"].shouldBeNull()
        }

        test("removes a node together with the nodes below it that the target selects as well") {
            val result = applied("  - target: $.info..*", REMOVE)

            result.root["info"] shouldBe nodeOf("{}")
            result.diagnostics.shouldBeEmpty()
        }

        test("is refused for the whole document") {
            val result = applied("  - target: $", REMOVE)

            result.codes shouldBe listOf(DiagnosticCodes.OVERLAY_UPDATE)
            result.root["info"][TITLE] shouldBe nodeOf("Petstore")
        }

        test("takes a node away once however often the target selects it") {
            val result = applied(
                targeting("$.info['title','title']"),
                REMOVE,
                "  - target: $.tags[0,0]",
                REMOVE,
                targeting("$.tags[?@.name == 'c', ?@.name]"),
                "    update: {x-seen: true}",
            )

            result.diagnostics.shouldBeEmpty()
            result.root["info"][TITLE].shouldBeNull()
            result.root["tags"] shouldBe nodeOf("[{name: b, x-seen: true}, {name: c, x-seen: true}]")
        }
    }

    context("an action that removes a requirement of an operation") {
        val alternatives = "[{key: [], legacy: []}, {oauth: [admin]}]"
        val secured = listOf(
            "security: [{key: []}]",
            "paths:",
            "  $ADMIN:",
            "    delete: {security: $alternatives}",
            "    get: {security: [{oauth: []}]}",
            "    x-example: {security: [{key: []}]}",
        )

        test("removes the one alternative that two selectors name") {
            listOf("?@.key || @.legacy", "?@.key, ?@.legacy").forEach { selector ->
                val target = targeting("$.paths['$ADMIN'].delete.security[$selector]")
                val result = overlaid(document = secured, overlay = overlayHead + listOf(target, REMOVE))

                result.diagnostics.shouldBeEmpty()
                result.root[PATHS][ADMIN]["delete"]["security"] shouldBe nodeOf("[{oauth: [admin]}]")
            }
        }

        test("is not noted when everyone was admitted before") {
            val open = listOf("paths: {/a: {get: {security: [{}, {key: []}]}, put: {security: [text, {key: []}]}}}")

            acting(open, targeting("$.paths['/a'].get.security[*]"), REMOVE).codes.shouldBeEmpty()
            acting(open, targeting("$.paths['/a'].put.security[1]"), REMOVE).codes.shouldBeEmpty()
            acting(open, targeting("$.paths['/a']..*"), REMOVE).codes.shouldBeEmpty()
        }

        test("is noted when the operation or the document admits everyone afterwards") {
            listOf(
                "$.paths['$ADMIN'].get.security[*]" to 1,
                "$.paths['$ADMIN'].get.security[*].oauth" to 1,
                "$.paths['$ADMIN'].delete.security[*]" to 1,
                "$.security" to 1,
                "$.security[0]" to 1,
                "$.paths['$ADMIN'].get.security" to 0,
                "$.paths['$ADMIN'].get" to 0,
                "$.paths['$ADMIN']['x-example'].security[*]" to 0,
            ).forEach { [target, notes] ->
                withClue(target) {
                    val result = overlaid(document = secured, overlay = overlayHead + listOf(targeting(target), REMOVE))

                    result.codes shouldBe List(notes) { DiagnosticCodes.OVERLAY_SECURITY }
                }
            }
        }
    }

    context("a target that selects nothing") {
        test("is reported and changes nothing") {
            val result = applied("  - target: $.servers", "    update: {url: /}")

            result.codes shouldBe listOf(DiagnosticCodes.OVERLAY_UNMATCHED)
            result.root["servers"].shouldBeNull()
        }
    }
})
