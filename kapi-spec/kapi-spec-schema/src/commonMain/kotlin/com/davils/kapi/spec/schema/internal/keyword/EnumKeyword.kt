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
import com.davils.kapi.spec.schema.internal.value.Instance
import com.davils.kapi.spec.schema.internal.value.InstanceOrder

internal class EnumKeyword private constructor(private val sorted: List<Instance>) : Keyword("enum") {
    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val isMatching = sorted.binarySearch(frame.instance, InstanceOrder(frame.run)) >= 0
        if (!isMatching) failed(frame, "The value is none of the ${sorted.size} values of the enumeration")
        return isMatching
    }

    companion object {
        fun of(values: List<Instance>): EnumKeyword {
            val order = InstanceOrder { }
            val sorted = values.sortedWith(order)
            val distinct = sorted.filterIndexed { index, value ->
                index == 0 || order.compare(a = sorted[index - 1], b = value) != 0
            }
            return EnumKeyword(distinct)
        }
    }
}
