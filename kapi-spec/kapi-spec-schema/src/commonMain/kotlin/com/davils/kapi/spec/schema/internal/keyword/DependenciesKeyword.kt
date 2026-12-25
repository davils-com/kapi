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

import com.davils.kapi.spec.schema.internal.evaluate.Evaluation
import com.davils.kapi.spec.schema.internal.evaluate.Frame
import com.davils.kapi.spec.schema.internal.evaluate.Keyword
import com.davils.kapi.spec.schema.internal.evaluate.inPlace
import com.davils.kapi.spec.schema.internal.value.Instance
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

internal class DependenciesKeyword(name: String, private val entries: List<Dependency>) : Keyword(name) {
    private val weight: Long = Weights.of(entries.map { it.property })

    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val members = frame.instance as? Instance.ObjectValue ?: return true
        frame.run.charge(weight)
        var isValid = true
        for (entry in entries) {
            val isPresent = members.indexOf(entry.property) != null
            val isPassed = !isPresent || satisfies(frame, members, entry)
            isValid = isValid && isPassed
            if (!isValid && !frame.isCollecting) break
        }
        return isValid
    }

    private suspend fun Evaluation.satisfies(frame: Frame, members: Instance.ObjectValue, entry: Dependency): Boolean {
        frame.run.charge(entry.weight)
        val required = entry.required.orEmpty()
        val missing = required.filter { property -> members.indexOf(property) == null }
        missing.forEach { property ->
            val message = "The property ${SafeText.quoted(property)} is missing, which " +
                "${SafeText.quoted(entry.property)} requires"
            failed(frame, message)
        }
        val schema = entry.schema ?: return missing.isEmpty()
        val result = inPlace(
            frame = frame,
            index = schema,
            keywordTrail = frame.trail(name, entry.property),
            sink = frame.sink,
        )
        frame.merge(result)
        return result != null
    }
}
