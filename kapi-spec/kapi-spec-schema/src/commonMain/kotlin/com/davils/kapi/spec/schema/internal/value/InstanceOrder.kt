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

package com.davils.kapi.spec.schema.internal.value

import com.davils.kapi.spec.schema.internal.Meter

private const val UNITS_PER_STEP: Int = 16
private const val CHARACTERS_PER_UNIT: Int = 4

internal class InstanceOrder(private val meter: Meter) : Comparator<Instance> {
    private var units: Int = 0

    override fun compare(a: Instance, b: Instance): Int {
        val pairs = ArrayDeque<Pair<Instance, Instance>>()
        var order = 0
        pairs.addLast(a to b)
        while (order == 0 && pairs.isNotEmpty()) {
            val [left, right] = pairs.removeLast()
            spend(1)
            val kinds = InstanceKind.of(left).compareTo(InstanceKind.of(right))
            order = kinds.takeIf { it != 0 } ?: compareAlike(left, right, pairs)
        }
        return order
    }

    private fun compareAlike(left: Instance, right: Instance, pairs: ArrayDeque<Pair<Instance, Instance>>): Int =
        when (left) {
            is Instance.NullValue -> 0
            is Instance.BooleanValue -> left.isTrue.compareTo((right as Instance.BooleanValue).isTrue)
            is Instance.NumberValue -> numbers(left = left.value, right = (right as Instance.NumberValue).value)
            is Instance.StringValue -> texts(left = left.value, right = (right as Instance.StringValue).value)
            is Instance.ArrayValue -> items(left, right as Instance.ArrayValue, pairs)
            is Instance.ObjectValue -> members(left, right as Instance.ObjectValue, pairs)
        }

    private fun numbers(left: Decimal, right: Decimal): Int {
        spend((left.digits.length + right.digits.length) / CHARACTERS_PER_UNIT)
        return left.compareTo(right)
    }

    private fun texts(left: String, right: String): Int {
        val lengths = left.length.compareTo(right.length)
        val isDecided = isSameObject(left, right) || lengths != 0
        if (isDecided) return lengths
        spend(left.length / CHARACTERS_PER_UNIT)
        return left.compareTo(right)
    }

    private fun isSameObject(left: Any, right: Any): Boolean = left === right

    private fun items(
        left: Instance.ArrayValue,
        right: Instance.ArrayValue,
        pairs: ArrayDeque<Pair<Instance, Instance>>,
    ): Int {
        val before = left.items
        val after = right.items
        val sizes = before.size.compareTo(after.size)
        if (sizes != 0) return sizes
        spend(before.size)
        before.indices.reversed().forEach { index -> pairs.addLast(before[index] to after[index]) }
        return 0
    }

    private fun members(
        left: Instance.ObjectValue,
        right: Instance.ObjectValue,
        pairs: ArrayDeque<Pair<Instance, Instance>>,
    ): Int {
        val leftOrder = left.order
        val rightOrder = right.order
        val sizes = leftOrder.size.compareTo(rightOrder.size)
        if (sizes != 0) return sizes
        spend(leftOrder.size)
        val keys = leftOrder.indices.asSequence().map { position ->
            texts(left = left.keys[leftOrder[position]], right = right.keys[rightOrder[position]])
        }
        val values = leftOrder.indices.map { position ->
            left.values[leftOrder[position]] to right.values[rightOrder[position]]
        }
        pairs.addAll(values.asReversed())
        return keys.firstOrNull { it != 0 } ?: 0
    }

    private fun spend(amount: Int) {
        units += amount
        if (units < UNITS_PER_STEP) return
        meter.charge(units.toLong() / UNITS_PER_STEP)
        units %= UNITS_PER_STEP
    }
}
