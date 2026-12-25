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

package com.davils.kapi.runtime.core.codec.internal

private const val MOST_HASHED: Int = 64

internal class Members<K : Comparable<K>, V> {
    private val hashed: LinkedHashMap<K, V> = LinkedHashMap()

    private var ordered: OrderedMembers<K, V>? = null

    val size: Int get() = ordered?.size ?: hashed.size

    fun add(key: K, value: V): Boolean {
        val before = size
        val target = targetOf(before)
        if (target == null) hashed[key] = value
        target?.set(key, value)
        return size > before
    }

    fun build(): Map<K, V> = ordered ?: hashed

    private fun targetOf(count: Int): OrderedMembers<K, V>? {
        if (count == MOST_HASHED && ordered == null) ordered = moved()
        return ordered
    }

    private fun moved(): OrderedMembers<K, V> {
        val target = OrderedMembers<K, V>()
        hashed.forEach { [key, value] -> target[key] = value }
        return target
    }

    companion object {
        fun <K : Comparable<K>, V> copyOf(source: Map<K, V>): Map<K, V> {
            val members = Members<K, V>()
            source.forEach { [key, value] -> members.add(key, value) }
            return members.build()
        }
    }
}
