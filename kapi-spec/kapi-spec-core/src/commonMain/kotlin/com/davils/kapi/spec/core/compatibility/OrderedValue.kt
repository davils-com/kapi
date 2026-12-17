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

package com.davils.kapi.spec.core.compatibility

import com.davils.kapi.spec.core.value.Value

private val ordering = DeepRecursiveFunction<Pair<Value, Value>, Int> { [left, right] -> compare(left, right) }

internal class OrderedValue(val value: Value) : Comparable<OrderedValue> {
    override fun compareTo(other: OrderedValue): Int = ordering(value to other.value)

    override fun equals(other: Any?): Boolean = other is OrderedValue && value == other.value

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = value.toString()
}

private suspend fun DeepRecursiveScope<Pair<Value, Value>, Int>.compare(left: Value, right: Value): Int {
    val kinds = left.kind.compareTo(right.kind)
    if (kinds != 0) return kinds
    return sameKind(left = left, right = right)
}

private suspend fun DeepRecursiveScope<Pair<Value, Value>, Int>.sameKind(left: Value, right: Value): Int = when (left) {
    is Value.Null -> 0
    is Value.Flag -> left.isTrue.compareTo((right as Value.Flag).isTrue)
    is Value.Number -> left.value.compareTo((right as Value.Number).value)
    is Value.Text -> left.value.compareTo((right as Value.Text).value)
    is Value.Sequence -> sequences(left = left.items, right = (right as Value.Sequence).items)
    is Value.Mapping -> mappings(left = left.entries, right = (right as Value.Mapping).entries)
}

private suspend fun DeepRecursiveScope<Pair<Value, Value>, Int>.sequences(left: List<Value>, right: List<Value>): Int {
    val shared = minOf(a = left.size, b = right.size)
    var order = 0
    var index = 0
    while (order == 0 && index < shared) {
        order = callRecursive(left[index] to right[index])
        index += 1
    }
    return order.takeIf { found -> found != 0 } ?: left.size.compareTo(right.size)
}

private suspend fun DeepRecursiveScope<Pair<Value, Value>, Int>.mappings(
    left: Map<String, Value>,
    right: Map<String, Value>,
): Int {
    val leftKeys = left.keys.sorted()
    val rightKeys = right.keys.sorted()
    val keys = sequences(left = leftKeys.map(Value::Text), right = rightKeys.map(Value::Text))
    if (keys != 0) return keys
    return sequences(left = leftKeys.mapNotNull(left::get), right = rightKeys.mapNotNull(right::get))
}
