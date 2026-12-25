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

package com.davils.kapi.spec.core.load

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Findings
import com.davils.kapi.spec.core.load.fixture.Loading
import com.davils.kapi.spec.core.load.fixture.yamlOf
import com.davils.kapi.spec.core.policy.SeverityPolicy
import com.davils.kapi.spec.core.source.Source
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.Severity
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val MAXIMUM: Int = 10

private val code: ViolationCode = ViolationCode("test.repeated-key")

private suspend fun review(vararg lines: String): List<Diagnostic> {
    val source = Source.Text(yamlOf(*lines), DocumentUri("memory:/api.yaml"))
    val loading = Loading(source)
    val document = loading.loader.root().shouldNotBeNull()
    val findings = Findings(
        policy = SeverityPolicy.Default,
        maximum = MAXIMUM,
        overflow = ViolationCode("test.overflow"),
        baseSeverity = { Severity.Error },
    )
    RepeatedKeys(findings, code).review(document)
    return findings.sorted(emptyMap())
}

private fun pointersOf(findings: List<Diagnostic>): List<JsonPointer?> =
    findings.map { finding -> finding.location?.pointer }

class RepeatedKeysTest : FunSpec({
    context("the keys of a mapping") {
        test("are reported when a number and a text read the same") {
            val finding = review("responses:", "  200: first", "  '200': second").single()

            finding.code shouldBe code
            finding.message shouldBe """The key "200" appears more than once with different types"""
            finding.location?.pointer shouldBe JsonPointer.of("responses", "200")
            finding.location?.position?.line shouldBe 2
            finding.snippet?.line shouldBe "  '200': second"
        }

        test("are looked at in every mapping of the document") {
            val findings = review("- {true: 1, 'true': 2}", "- [{null: 1, 'null': 2}]", "- ? [1]", "  : {1: 1, '1': 2}")

            pointersOf(findings) shouldBe listOf(
                JsonPointer.of("0", "true"),
                JsonPointer.of("1", "0", "null"),
                JsonPointer.of("2", "", "1"),
            )
        }

        test("are accepted when their texts differ, whatever their types are") {
            review("200: first", "'201': second", "default: third", "? [200]", ": fourth").shouldBeEmpty()
            review("ok: first", "failed: second").shouldBeEmpty()
        }
    }
})
