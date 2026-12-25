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

internal class FormatKeyword(private val format: String) : Keyword("format") {
    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val isNumeric = FormatAssertions.isNumeric(format)
        val text = textOf(frame.instance, isNumeric) ?: return true
        frame.run.refuseLongText(text)
        frame.run.charge(FormatWork.of(format, text))
        val isValid = FormatAssertions.check(format, text) != false
        val kind = "number".takeIf { isNumeric } ?: "string"
        if (!isValid) failed(frame, "The $kind is no valid ${SafeText.quoted(format)}")
        return isValid
    }

    private fun textOf(instance: Instance, isNumeric: Boolean): String? {
        val number = (instance as? Instance.NumberValue)?.run { value.canonical }
        val text = (instance as? Instance.StringValue)?.value
        return number.takeIf { isNumeric } ?: text.takeUnless { isNumeric }
    }
}
