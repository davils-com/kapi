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

package com.davils.kapi.runtime.core.parameter

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.parameter.fixture.entry
import com.davils.kapi.runtime.core.parameter.fixture.format
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

private const val HALF: String = "a\uD83D"

private const val WHOLE: String = "a😀"

private const val ENCODED: String = "a%F0%9F%98%80"

private val simple: ParameterFormat = format(ParameterStyle.Simple)

private val query: ParameterFormat = format(ParameterStyle.Form)

private val halves: List<ParameterValue> = listOf(
    ParameterValue.Text(HALF),
    ParameterValue.Text("\uDE00\uD83D"),
    ParameterValue.Items(listOf("b", HALF)),
    ParameterValue.Fields(mapOf(HALF to "b")),
    ParameterValue.Fields(mapOf("b" to HALF)),
)

class LoneSurrogateTest : FunSpec({
    test("a lone surrogate is refused in a path, a query and a cookie") {
        halves.forEach { value ->
            simple.pathSegmentOrNull(value).shouldBeNull()
            query.entriesOrNull(value).shouldBeNull()
            query.cookieEntriesOrNull(value).shouldBeNull()
        }
    }

    test("a surrogate pair is written as one character") {
        val value = ParameterValue.Text(WHOLE)

        simple.pathSegmentOrNull(value) shouldBe ENCODED
        query.entriesOrNull(value) shouldBe listOf(entry(WHOLE))
        query.cookieEntriesOrNull(value) shouldBe listOf(entry(ENCODED))
    }

    test("a form with a lone surrogate is not written") {
        val form = Codecs.Default.codecFor("application/x-www-form-urlencoded").shouldNotBeNull()
        val texts = MapSerializer(String.serializer(), String.serializer())

        shouldThrow<IllegalArgumentException> { form.encode(texts, mapOf("a" to HALF)) }
        shouldThrow<IllegalArgumentException> { form.encode(texts, mapOf(HALF to "a")) }
    }
})
