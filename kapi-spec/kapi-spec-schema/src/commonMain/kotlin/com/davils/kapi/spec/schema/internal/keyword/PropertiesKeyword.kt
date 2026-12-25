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
import com.davils.kapi.spec.schema.internal.evaluate.descend
import com.davils.kapi.spec.schema.internal.value.Instance

internal class PropertiesKeyword(private val entries: List<Pair<String, Int>>) : Keyword("properties") {
    private val weight: Long = Weights.of(entries.map { it.first })

    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val members = frame.instance as? Instance.ObjectValue ?: return true
        frame.run.charge(weight)
        var isValid = true
        for ([property, child] in entries) {
            val isPassed = checked(frame = frame, members = members, property = property, child = child)
            isValid = isValid && isPassed
            if (!isValid && !frame.isCollecting) break
        }
        return isValid
    }

    private suspend fun Evaluation.checked(
        frame: Frame,
        members: Instance.ObjectValue,
        property: String,
        child: Int,
    ): Boolean {
        val index = members.indexOf(property) ?: return true
        frame.evaluated.mark(index)
        return descend(
            frame = frame,
            index = child,
            child = members.values[index],
            token = property,
            keywordTrail = frame.trail(name, property),
            sink = frame.sink,
        )
    }
}
