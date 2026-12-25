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

internal class UniqueItemsKeyword : Keyword("uniqueItems") {
    override suspend fun Evaluation.evaluate(frame: Frame): Boolean {
        val items = (frame.instance as? Instance.ArrayValue ?: return true).items
        frame.run.charge(items.size.toLong())
        val equality = InstanceOrder(frame.run)
        val order = items.indices.sortedWith { left, right -> equality.compare(a = items[left], b = items[right]) }
        val duplicate = (1 until order.size).firstOrNull { position ->
            equality.compare(a = items[order[position]], b = items[order[position - 1]]) == 0
        }
        val positions = duplicate?.let { position -> listOf(order[position - 1], order[position]).sorted() }
        if (positions != null) failed(frame, "The items at ${positions.first()} and ${positions.last()} are equal")
        return positions == null
    }
}
