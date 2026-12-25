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
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContainAnyOf
import org.gradle.testfixtures.ProjectBuilder
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText

class BuildOutputsTest : FunSpec({
    test("the outputs of every project are left out, a folder of the document that is only named like them is not") {
        val base = createTempDirectory("kapi-outputs")
        val paths = listOf(
            "api.yaml",
            "out/report.yaml",
            ".gradle/state.yaml",
            ".kotlin/state.yaml",
            "shop/build.gradle.kts",
            "shop/build/report.yaml",
            "tags/build/types.yaml",
        )
        paths.forEach { path ->
            val file = base.resolve(path)
            file.parent.createDirectories()
            file.writeText("a: 1")
        }
        val builder = ProjectBuilder.builder()
        val project = builder.withProjectDir(base.toFile()).build()
        project.layout.buildDirectory.set(base.resolve("out").toFile())

        val tree = project.fileTree(base.toFile())
        val kept = tree.matching { patterns -> patterns.exclude(BuildOutputs(project.layout.buildDirectory)) }
        val names = kept.files.map { file -> file.relativeTo(base.toFile()).invariantSeparatorsPath }

        names shouldContainAll listOf("api.yaml", "shop/build.gradle.kts", "tags/build/types.yaml")
        names shouldNotContainAnyOf listOf(
            "out/report.yaml",
            ".gradle/state.yaml",
            ".kotlin/state.yaml",
            "shop/build/report.yaml",
        )
    }
})
