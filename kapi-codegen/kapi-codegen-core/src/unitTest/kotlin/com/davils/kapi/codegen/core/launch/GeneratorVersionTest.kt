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

package com.davils.kapi.codegen.core.launch

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val OWN: String = "2.1.0"

private const val GIVEN: String = "9.9.9"

class GeneratorVersionTest : FunSpec({
    test("the version in the manifest of the generator wins over the given one") {
        val title = "com.davils.kapi.codegen.core"
        GeneratorVersion.chosen(title = title, version = OWN, given = GIVEN) shouldBe OWN
    }

    test("the given version stands for a generator without a manifest or inside another archive") {
        GeneratorVersion.chosen(title = null, version = null, given = GIVEN) shouldBe GIVEN
        GeneratorVersion.chosen(title = "bundle", version = OWN, given = GIVEN) shouldBe GIVEN
    }
})
