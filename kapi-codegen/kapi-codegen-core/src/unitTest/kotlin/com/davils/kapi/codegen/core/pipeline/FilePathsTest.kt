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

package com.davils.kapi.codegen.core.pipeline

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.GeneratedFileKind
import com.davils.kapi.codegen.core.GeneratedPlatform
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val PET: String = "a/Pet.kt"

private fun findingsOf(vararg paths: String): List<Diagnostic> {
    val files = paths.map { path ->
        GeneratedFile(
            path = path,
            kind = GeneratedFileKind.Kotlin,
            content = "",
            platform = GeneratedPlatform.Common,
        )
    }
    val findings = Findings()
    FilePaths.audit(files, findings, CodegenCodes.NAME_COLLISION)
    return findings.sorted()
}

class FilePathsTest : FunSpec({
    context("two generated files") {
        test("collide when a file system that ignores case takes them for one") {
            val found = findingsOf(PET, "a/PET.kt", "b/Pet.kt").single()

            found.code shouldBe CodegenCodes.NAME_COLLISION
            found.message shouldContain "2 generated types become the file \"a/Pet.kt\""
            found.message shouldContain "name one of them with x-kapi-name"
        }

        test("are none when their folders or their names differ") {
            findingsOf(PET, "b/Pet.kt", "a/Cat.kt").shouldBeEmpty()
        }
    }
})
