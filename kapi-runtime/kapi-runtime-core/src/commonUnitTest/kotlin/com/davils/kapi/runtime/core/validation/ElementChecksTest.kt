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

private const val TOO_LONG: String = "is too long"

private val short: ValidationScope.(String) -> Unit = { text ->
    if (text.length > 1) fail(TOO_LONG, ConstraintViolationCodes.MAX_LENGTH)
}

private fun found(check: ValidationScope.() -> Unit): List<String> {
    val subject = object : Validatable {
        override fun ValidationScope.validate() = check()
    }
    return subject.validate("subject").violations.map { violation -> "${violation.path} ${violation.message}" }
}

class ElementChecksTest : FunSpec({
    context("the checks of elements") {
        test("report under the index of an item and the escaped key of an entry") {
            found { eachItem(listOf("a", "bb", "cc"), short) } shouldBe listOf("[1] $TOO_LONG", "[2] $TOO_LONG")
            found { eachEntry(mapOf("a" to "b", "x\"" to "yy"), short) } shouldBe listOf("""["x\""] $TOO_LONG""")
        }

        test("nest") {
            found { eachItem(listOf(listOf("a"), listOf("a", "bb"))) { items -> eachItem(items, short) } } shouldBe
                listOf("[1][1] $TOO_LONG")
        }

        test("report nothing for elements that keep the rules or no elements") {
            found { eachItem(listOf("a"), short) }.shouldBeEmpty()
            found { eachEntry(emptyMap(), short) }.shouldBeEmpty()
        }
    }
})
