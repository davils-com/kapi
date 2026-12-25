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

package com.davils.kapi.codegen.core

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val PNG: String = "image/png"

private const val JPEG: String = "image/jpeg"

private const val LAST: String = "d/e"

private const val PLAIN: String = "text/plain"

private const val IMAGES: String = "image/*"

private val lists: Map<String, List<String>> = mapOf(
    "" to listOf(""),
    PNG to listOf(PNG),
    "$PNG, $JPEG" to listOf(PNG, JPEG),
    "$PNG,, $JPEG" to listOf(PNG, "", JPEG),
    """a/b; c="x, y"; e=f, d/e""" to listOf("""a/b; c="x, y"; e=f""", LAST),
    """a/b; c="x\", y"; e=f, d/e""" to listOf("""a/b; c="x\", y"; e=f""", LAST),
    """a/b; c="x\\"; e=f, d/e""" to listOf("""a/b; c="x\\"; e=f""", LAST),
    """a/b\, d/e""" to listOf("""a/b\""", LAST),
)

class MediaTypesTest : FunSpec({
    context("a list of media types") {
        lists.forEach { [text, types] ->
            test("ends a type at a comma outside a quoted parameter: $text") {
                MediaTypes.listed(text) shouldBe types
            }
        }
    }

    context("a media range") {
        test("holds the types it matches and nothing when it is no range") {
            MediaTypes.holds(range = IMAGES, type = PNG) shouldBe true
            MediaTypes.holds(range = IMAGES, type = PLAIN) shouldBe false
            MediaTypes.holds(range = "no range", type = PLAIN) shouldBe false
        }
    }
})
