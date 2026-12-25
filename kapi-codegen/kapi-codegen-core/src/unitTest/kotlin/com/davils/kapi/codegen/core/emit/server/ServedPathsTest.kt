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

package com.davils.kapi.codegen.core.emit.server

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val MOST_LENGTH: Int = 2_048

private val served: List<String> = listOf(
    "/",
    "/pets",
    "/pets/{petId}",
    "/pets/{pet_id}.{format-1}",
    "/{A.z}/Z9",
    "/" + "a".repeat(MOST_LENGTH - 1),
)

private val refused: List<String> = listOf(
    "",
    "pets",
    "/" + "a".repeat(MOST_LENGTH),
    "/pets/*",
    "/pets?a",
    "/pets#a",
    "/my pets",
    "/pets\u0000",
    "/pets/{petId",
    "/pets/petId}",
    "/pets/}petId{",
    "/pets/{}",
    "/pets/{pet id}",
    "/pets/{pet~id}",
    "/pets/{p\u00e9t}",
    "/pets/{pet@}",
    "/pets/{pet[}",
    "/pets/{a}{b",
)

class ServedPathsTest : FunSpec({
    context("the path of an operation") {
        served.forEach { path ->
            test("can be served by a route: ${path.take(MOST_SHOWN)}") {
                ServedPaths.isServed(path) shouldBe true
            }
        }

        refused.forEachIndexed { index, path ->
            test("cannot be served when a route would read it differently: $index ${path.take(MOST_SHOWN)}") {
                ServedPaths.isServed(path) shouldBe false
            }
        }
    }
}) {
    private companion object {
        const val MOST_SHOWN: Int = 20
    }
}
