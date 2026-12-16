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

package com.davils.kapi.spec.schema.internal.keyword

import com.davils.kapi.spec.schema.internal.evaluate.Evaluation
import com.davils.kapi.spec.schema.internal.evaluate.Frame
import com.davils.kapi.spec.schema.internal.evaluate.Keyword
import com.davils.kapi.spec.schema.internal.evaluate.inPlace

internal class ConditionalKeyword(
    private val condition: Int,
    private val consequence: Int?,
    private val alternative: Int?,
) : Keyword("if") {
    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val result = inPlace(frame = frame, index = condition, keywordTrail = frame.trail(name), sink = null)
        frame.merge(result)
        val branch = consequence.takeIf { result != null } ?: alternative.takeIf { result == null }
        val token = "then".takeIf { result != null } ?: "else"
        val outcome = branch?.let { index ->
            inPlace(
                frame = frame,
                index = index,
                keywordTrail = frame.trail(token),
                sink = frame.sink,
            )
        }
        frame.merge(outcome)
        return branch == null || outcome != null
    }
}
