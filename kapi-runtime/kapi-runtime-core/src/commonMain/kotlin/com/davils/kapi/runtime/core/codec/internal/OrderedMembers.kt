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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedIndex

internal class OrderedMembers<K : Comparable<K>, V> : AbstractMap<K, V>() {
    private val index: OrderedIndex<K> = OrderedIndex()

    private val names: ArrayList<K> = ArrayList()

    private val contents: ArrayList<V> = ArrayList()

    override val size: Int get() = names.size

    override val entries: Set<Map.Entry<K, V>> = Entries()

    override fun get(key: K): V? = index.ordinalOf(key)?.let(contents::get)

    override fun containsKey(key: K): Boolean = index.ordinalOf(key) != null

    operator fun set(key: K, value: V) {
        val ordinal = index.ordinalFor(key)
        if (ordinal < names.size) {
            contents[ordinal] = value
            return
        }
        names += key
        contents += value
    }

    private inner class Entries : AbstractSet<Map.Entry<K, V>>() {
        override val size: Int get() = names.size

        override fun contains(element: Map.Entry<K, V>): Boolean {
            val ordinal = index.ordinalOf(element.key)
            return ordinal != null && contents[ordinal] == element.value
        }

        override fun iterator(): Iterator<Map.Entry<K, V>> {
            val ordinals = names.indices.asSequence()
            return ordinals.map(::Entry).iterator()
        }
    }

    private inner class Entry(private val ordinal: Int) : Map.Entry<K, V> {
        override val key: K get() = names[ordinal]

        override val value: V get() = contents[ordinal]

        override fun equals(other: Any?): Boolean = other is Map.Entry<*, *> && key == other.key && value == other.value

        override fun hashCode(): Int = key.hashCode() xor value.hashCode()

        override fun toString(): String = listOf(key, value).joinToString("=")
    }
}
