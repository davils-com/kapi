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

package com.davils.kapi.spec.schema.internal.keyword

import com.davils.kapi.spec.schema.internal.FormatAssertions
import com.davils.kapi.spec.schema.internal.evaluate.Evaluation
import com.davils.kapi.spec.schema.internal.evaluate.Frame
import com.davils.kapi.spec.schema.internal.evaluate.Keyword
import com.davils.kapi.spec.schema.internal.value.Instance
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val CHARACTERS_PER_STEP: Int = 16

internal class FormatKeyword(private val format: String) : Keyword("format") {
    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val text = (frame.instance as? Instance.StringValue ?: return true).value
        frame.run.refuseLongText(text)
        frame.run.charge(text.length.toLong() / CHARACTERS_PER_STEP + 1L)
        val isValid = FormatAssertions.check(format, text) != false
        if (!isValid) failed(frame, "The string is no valid ${SafeText.quoted(format)}")
        return isValid
    }
}
