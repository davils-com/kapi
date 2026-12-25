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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.validation.ConstraintViolationCodes
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validate
import com.davils.kore.core.validation.violation.Violation
import com.davils.kore.core.validation.violation.ViolationCode

private const val ANSWER: String = "answer"

private const val MOST_SHOWN: Int = 3

private val tolerated: Set<ViolationCode> = setOf(
    ConstraintViolationCodes.ENUM,
    ConstraintViolationCodes.ADDITIONAL_PROPERTIES,
    ViolationCode.TOO_MANY,
)

internal object AnswerRules {
    fun <T> check(decoded: Decoding.Decoded<T>, rule: ValidationScope.(T) -> Unit): Decoding<T> {
        val answer = object : Validatable {
            override fun ValidationScope.validate() = rule(decoded.value)
        }
        val report = answer.validate(ANSWER)
        val broken = report.errors.filterNot { violation -> violation.code in tolerated }
        if (broken.isEmpty()) return decoded
        return Decoding.Failed("The content breaks the rules of its schema: " + shown(broken))
    }

    private fun shown(broken: List<Violation>): String {
        val more = ", …".takeIf { broken.size > MOST_SHOWN }.orEmpty()
        val texts = broken.take(MOST_SHOWN).map { violation -> listOf(violation.path, violation.code) }
        return texts.joinToString { parts -> parts.joinToString(" ").trim() } + more
    }
}
