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

package com.davils.kapi.spec.asyncapi

import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.value.Value
import com.davils.kore.core.annotation.DavilsInternal

private const val REFERENCE: String = $$"$ref"

internal class ValueMerge(private val isPlaced: Boolean, private val onCopy: (Int) -> Unit) {
    private val merging = DeepRecursiveFunction<Pair<Value, Value>, Value> { [own, inherited] -> merge(own, inherited) }

    fun merged(own: Value, inherited: Value): Value = merging(own to inherited)

    fun <K : Comparable<K>> merged(own: Map<K, Value>, inherited: Map<K, Value>): Map<K, Value> {
        onCopy(inherited.size)
        val entries = KeyedMap<K, Value>()
        entries.putAll(inherited)
        own.forEach { [name, value] ->
            entries[name] = entries[name]?.let { other -> merged(own = value, inherited = other) } ?: value
        }
        return entries
    }

    private suspend fun DeepRecursiveScope<Pair<Value, Value>, Value>.merge(own: Value, inherited: Value): Value {
        val declared = own as? Value.Mapping
        val other = inherited as? Value.Mapping
        val isWhole = declared == null || other == null || REFERENCE in declared.entries || REFERENCE in other.entries
        if (isWhole) return own
        onCopy(declared.entries.size + other.entries.size)
        val entries = KeyedMap<String, Value>()
        entries.putAll(other.entries)
        declared.entries.forEach { [name, value] ->
            entries[name] = entries[name]?.let { found -> callRecursive(value to found) } ?: value
        }
        return Value.Mapping(entries = entries, location = own.location.takeIf { isPlaced })
    }
}
