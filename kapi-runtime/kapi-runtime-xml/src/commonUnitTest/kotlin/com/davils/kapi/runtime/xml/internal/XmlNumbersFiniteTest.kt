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

package com.davils.kapi.runtime.xml.internal

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.SerializationException

class XmlNumbersFiniteTest : FunSpec({
    test("a finite number is handed on as it is") {
        XmlNumbers.finite(Double.MAX_VALUE) shouldBe Double.MAX_VALUE
        XmlNumbers.finite(Float.MAX_VALUE) shouldBe Float.MAX_VALUE
    }

    listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { number ->
        test("a number that is not finite is refused: $number") {
            shouldThrow<SerializationException> { XmlNumbers.finite(number) }
            shouldThrow<SerializationException> { XmlNumbers.finite(number.toFloat()) }
        }
    }
})
