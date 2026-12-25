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

package com.davils.kapi.runtime.server.internal

import com.davils.kontinuity.core.InstanceName
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val COMPONENT: String = "kapi-server-operations"

private val named: Map<String, String> = mapOf(
    "ok" to "ok",
    "petAdopted" to "pet-adopted",
    "probeGET" to "probe-get",
    "ShowPets" to "show-pets",
    "list_pets" to "list-pets",
    "pets/{petId}.get" to "pets-pet-id-get",
    "v2Search" to "v2-search",
)

class InstanceNamesTest : FunSpec({
    test("an operation is named in the lower-case words an instance name allows") {
        named.forEach { [operation, words] ->
            InstanceNames.of(COMPONENT, operation) shouldBe "$COMPONENT.$words"
        }
    }

    test("an operation whose name cannot be written that way leaves the name of the component") {
        listOf("2fa", "\u00e4\u00f6", "--", "a".repeat(InstanceName.MAXIMUM_LENGTH)).forEach { operation ->
            InstanceNames.of(COMPONENT, operation) shouldBe COMPONENT
        }
    }
})
