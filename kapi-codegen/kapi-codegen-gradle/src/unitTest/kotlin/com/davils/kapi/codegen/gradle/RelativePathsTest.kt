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
import java.io.File

private val folder: File = File("/work/specs")

class RelativePathsTest : FunSpec({
    test("a file is named by its path from the folder, whether it is below or beside it") {
        RelativePaths.of(file = File("/work/specs/v1/pets.yaml"), folder = folder) shouldBe "v1/pets.yaml"
        RelativePaths.of(file = File("/work/shared/pets.yaml"), folder = folder) shouldBe "../shared/pets.yaml"
    }

    test("a file under another root has no path from the folder and keeps its own") {
        RelativePaths.of(file = File("elsewhere/pets.yaml"), folder = folder) shouldBe "elsewhere/pets.yaml"
    }
})
