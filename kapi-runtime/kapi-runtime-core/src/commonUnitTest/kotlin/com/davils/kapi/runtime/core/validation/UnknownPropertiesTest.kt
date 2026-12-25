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

package com.davils.kapi.runtime.core.validation

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validate
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private fun found(vararg names: String): List<Pair<String, String>> {
    val subject = object : Validatable {
        override fun ValidationScope.validate() = unknownProperties(names.toList())
    }
    return subject.validate("subject").violations.map { violation -> violation.path.toString() to violation.code.value }
}

class UnknownPropertiesTest : FunSpec({
    test("every name fails under its own path, escaped where it is no plain name") {
        found("admin", "a.b", "") shouldBe
            listOf("admin", """["a.b"]""", """[""]""").map { path ->
                path to ConstraintViolationCodes.ADDITIONAL_PROPERTIES.value
            }
    }

    test("no name fails nothing") {
        found().shouldBeEmpty()
    }
})
