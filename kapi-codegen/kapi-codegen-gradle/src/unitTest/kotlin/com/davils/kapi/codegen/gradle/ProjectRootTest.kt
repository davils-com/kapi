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

package com.davils.kapi.codegen.gradle

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testkit.runner.TaskOutcome

private const val GENERATE: String = "kapiGeneratePetstore"

private const val TASK: String = ":$GENERATE"

private const val PETSTORE: String = "petstore.yaml"

private const val API: String = "api/"

private const val BASELINE: String = "api/petstore-1.0.0.yaml"

private const val SCRIPT: String = "build.gradle"

private const val PINNED: String = "1.2.3"

private const val REPORTS: String = "build/reports/kapi/petstore"

private const val PROVENANCE: String =
    "build/generated/kapi/petstore/resources/META-INF/kapi/openapi/petstore.provenance.json"

private fun consumerOf(folder: String, vararg settings: String): Consumer {
    val consumer = Consumer.create(isInProcess = false)
    val template = fixture("diagnostics.gradle")
    val lines = settings.toList() + """source = file("$folder$PETSTORE")"""
    val script = template.replace(oldValue = "ACKNOWLEDGEMENTS", newValue = lines.joinToString("\n"))
    consumer.write(path = SCRIPT, content = script)
    consumer.write(path = folder + PETSTORE, content = fixture(PETSTORE))
    return consumer
}

private fun digestIn(provenance: String): String {
    val sources = provenance.substringAfter(""""sources"""")
    return sources.substringAfter("sha256:").substringBefore('"')
}

class ProjectRootTest : FunSpec({
    test("a document in the folder of the project builds beside its outputs and is up to date the second time") {
        val consumer = consumerOf(folder = "", """compatibility { baseline = file("$BASELINE") }""")
        consumer.write(path = BASELINE, content = fixture(PETSTORE))

        consumer.build("build", GENERATE, "--configuration-cache")
        val second = consumer.build("build", GENERATE, "--configuration-cache")
        consumer.write(path = "api/other.yaml", content = "a: 1\n")
        val third = consumer.build(GENERATE)

        second.output shouldContain "Reusing configuration cache."
        second.outcomeOf(TASK) shouldBe TaskOutcome.UP_TO_DATE
        second.outcomeOf(":kapiCompatibilityPetstore") shouldBe TaskOutcome.UP_TO_DATE
        third.outcomeOf(TASK) shouldBe TaskOutcome.SUCCESS
    }

    test("the locations of the SARIF log start at the root project") {
        val consumer = consumerOf(folder = "src/main/openapi/")
        consumer.write(path = "src/main/openapi/$PETSTORE", content = fixture(PETSTORE) + "inof: x\n")

        consumer.fail(GENERATE)

        consumer.read("$REPORTS/report.sarif") shouldContain """"uri": "src/main/openapi/$PETSTORE""""
        consumer.read("$REPORTS/report.json") shouldContain """"file": "$PETSTORE""""
    }

    test("a document with other line endings gets a provenance with its own digest") {
        val consumer = consumerOf(folder = API)
        consumer.build(GENERATE)
        val before = digestIn(consumer.read(PROVENANCE))

        val windows = fixture(PETSTORE).replace(oldValue = "\n", newValue = "\r\n")
        consumer.write(path = "api/$PETSTORE", content = windows)
        val result = consumer.build(GENERATE)

        result.outcomeOf(TASK) shouldBe TaskOutcome.SUCCESS
        digestIn(consumer.read(PROVENANCE)) shouldNotBe before
    }

    test("the provenance names the version of the generator that ran, not the one of the build") {
        val consumer = consumerOf(folder = API)
        val script = consumer.read(SCRIPT)
        val pinned = script.replace(oldValue = "kapi {", newValue = """kapi { version = "$PINNED"; """)
        consumer.write(path = SCRIPT, content = pinned)

        consumer.build(GENERATE)

        consumer.read(PROVENANCE) shouldNotContain PINNED
        consumer.read(PROVENANCE) shouldNotContain "development"
        consumer.read("$REPORTS/report.sarif") shouldNotContain PINNED
    }
})
