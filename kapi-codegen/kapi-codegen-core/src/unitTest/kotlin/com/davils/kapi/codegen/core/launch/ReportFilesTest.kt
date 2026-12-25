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

package com.davils.kapi.codegen.core.launch

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val nowhere: LaunchDiagnostic = LaunchDiagnostic(
    code = "codegen.a",
    isError = true,
    message = "m",
    file = null,
    line = null,
    column = null,
)

private val unpositioned: LaunchDiagnostic = LaunchDiagnostic(
    code = "codegen.b",
    isError = false,
    message = "n",
    file = "api/a.yaml",
    line = null,
    column = null,
)

private val forged: LaunchDiagnostic = LaunchDiagnostic(
    code = "codegen.d",
    isError = false,
    message = "o",
    file = "types\nforged.yaml",
    line = 2,
    column = 9,
)

private fun report(diagnostic: LaunchDiagnostic): LaunchReport = LaunchReport(
    outcome = LaunchOutcome.Refused,
    reason = null,
    diagnostics = listOf(diagnostic),
    files = emptyList(),
)

private fun resultOf(diagnostic: LaunchDiagnostic, folder: List<String> = emptyList()): JsonObject {
    val sarif = ReportFiles.sarif(report = report(diagnostic), version = "1.0.0", folder = folder)
    val runs = sarif.getValue("runs").jsonArray
    val run = runs.single().jsonObject
    val results = run.getValue("results").jsonArray
    return results.single().jsonObject
}

private fun locationsOf(diagnostic: LaunchDiagnostic): JsonArray = resultOf(diagnostic).getValue("locations").jsonArray

class ReportFilesTest : FunSpec({
    test("a file is escaped in the rendered line and keeps its name in the JSON report") {
        val report = report(forged)
        val json = ReportFiles.json(report, LaunchVerdict.of(report, emptyMap()))
        val diagnostics = json.getValue("diagnostics").jsonArray
        val diagnostic = diagnostics.single().jsonObject

        forged.render() shouldBe """types\nforged.yaml:2:9: warning: [codegen.d] o"""
        diagnostic.getValue("file").jsonPrimitive.content shouldBe forged.file
    }

    context("the SARIF log of a finding") {
        test("has no location for a finding that names no file") {
            locationsOf(nowhere) shouldBe JsonArray(emptyList())
        }

        test("shows no link that a name of the document could place") {
            val linked = LaunchDiagnostic(
                code = "codegen.c",
                isError = true,
                message = """The name '[Close](https://example.com)' \ is taken""",
                file = null,
                line = null,
                column = null,
            )
            val message = resultOf(linked).getValue("message").jsonObject
            val text = message.getValue("text").jsonPrimitive

            text.content shouldBe """The name '\[Close\](https://example.com)' \\ is taken"""
        }

        test("names its file as a URI from the folder of the root project") {
            val spaced = LaunchDiagnostic(
                code = "codegen.e",
                isError = true,
                message = "p",
                file = "a:b/shared parts #1é.yaml",
                line = 1,
                column = 1,
            )
            val locations = resultOf(spaced, listOf("src", "main api")).getValue("locations").jsonArray
            val location = locations.single().jsonObject
            val physical = location.getValue("physicalLocation").jsonObject
            val artifact = physical.getValue("artifactLocation").jsonObject

            artifact.getValue("uri").jsonPrimitive.content shouldBe
                "src/main%20api/a%3Ab/shared%20parts%20%231%C3%A9.yaml"
        }

        test("starts at the first line of its file for a finding without a position") {
            val location = locationsOf(unpositioned).single().jsonObject
            val physical = location.getValue("physicalLocation").jsonObject
            val region = physical.getValue("region") as JsonObject

            region.keys shouldBe setOf("startLine")
            region.getValue("startLine").toString() shouldBe "1"
        }
    }
})
