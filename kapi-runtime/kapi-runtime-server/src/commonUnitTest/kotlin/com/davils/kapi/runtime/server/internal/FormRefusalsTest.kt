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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.form.formLimits
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.encodeToByteString

private const val LONGEST: Int = 12

private const val LONGEST_FIELD: Int = 6

private fun isTooLarge(content: String, type: MediaType = MediaType.FormUrlEncoded): Boolean {
    val limits = formLimits {
        maxLength = LONGEST
        maxFields = 2
        maxFieldLength = LONGEST_FIELD
    }
    return FormRefusals.isTooLarge(content.encodeToByteString(), type, limits)
}

class FormRefusalsTest : FunSpec({
    test("a form is too large when it is too long, has too many fields or one that is too long") {
        listOf("a=1&b=2222222", "a=1&b=2&c=3", "a=1234567").forEach { content -> isTooLarge(content) shouldBe true }
    }

    test("a form that is within the limits or no form at all is not too large") {
        listOf("a=1&b=2", "a=%zz", "a=%ff").forEach { content -> isTooLarge(content) shouldBe false }
        isTooLarge("a=1&b=2222222", MediaType.Json) shouldBe false
    }
})
