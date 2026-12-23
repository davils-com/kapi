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

import com.davils.kapi.codegen.core.asyncapi.fixture.Compiler
import com.davils.kapi.codegen.core.asyncapi.fixture.internalFilesOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val documents: List<String> = listOf("chat.yaml", "features.yaml", "hostile.yaml", "quotes.yaml")

class InternalVisibilityTest : FunSpec({
    context("the recorded documents as an internal api") {
        documents.forEach { name ->
            test("$name compiles without a warning") {
                val compilation = Compiler.compile(internalFilesOf(name))

                compilation.messages shouldBe ""
                compilation.isSuccessful shouldBe true
            }
        }
    }
})
