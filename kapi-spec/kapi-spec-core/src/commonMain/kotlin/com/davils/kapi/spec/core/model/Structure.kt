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

package com.davils.kapi.spec.core.model

import com.davils.kapi.spec.core.value.Extensions
import com.davils.kapi.spec.core.value.Value
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.reflect.KClass

private const val SEED: Int = 1

private const val FACTOR: Int = 31

internal object Structure {
    private val sameness = DeepRecursiveFunction<Pair<Any?, Any?>, Boolean> { [left, right] ->
        same(left = partOf(left), right = partOf(right))
    }

    private val hashing = DeepRecursiveFunction<Any?, Int> { value -> hash(partOf(value)) }

    private val texts = DeepRecursiveFunction<Value, String> { value -> text(value) }

    fun isSame(left: Any?, right: Any?): Boolean = sameness(left to right)

    fun hashOf(value: Any?): Int = hashing(value)

    fun textOf(value: Value): String = texts(value)

    private fun partOf(value: Any?): Part = modelOf(value) ?: valueOf(value) ?: collectionOf(value) ?: Part.Leaf(value)

    private fun modelOf(value: Any?): Part? {
        val element = (value as? Element)?.let { found -> Part.Whole(found::class, found.parts) }
        val inline = (value as? Referable.Inline<*>)?.let { found ->
            Part.Whole(Referable.Inline::class, listOf(found.value))
        }
        return element ?: inline
    }

    private fun valueOf(value: Any?): Part? {
        val sequence = (value as? Value.Sequence)?.let { found -> Part.Whole(Value.Sequence::class, found.items) }
        val mapping = (value as? Value.Mapping)?.let { found -> Part.Keyed(Value.Mapping::class, found.entries) }
        val extensions = (value as? Extensions)?.let { found -> Part.Keyed(Extensions::class, found.entries) }
        return sequence ?: mapping ?: extensions
    }

    private fun collectionOf(value: Any?): Part? {
        val list = (value as? List<*>)?.let { found -> Part.Whole(List::class, found) }
        val map = (value as? Map<*, *>)?.let { found -> Part.Keyed(Map::class, found) }
        return list ?: map
    }

    private suspend fun DeepRecursiveScope<Pair<Any?, Any?>, Boolean>.same(left: Part, right: Part): Boolean =
        when (left) {
            is Part.Whole -> {
                val isSameType = right is Part.Whole && left.type == right.type
                isSameType && sameItems(left = left.items, right = right.items)
            }

            is Part.Keyed -> {
                val isSameType = right is Part.Keyed && left.type == right.type
                isSameType && sameEntries(left = left.entries, right = right.entries)
            }

            is Part.Leaf -> {
                right is Part.Leaf && left.value == right.value
            }
        }

    private suspend fun DeepRecursiveScope<Pair<Any?, Any?>, Boolean>.sameItems(
        left: List<*>,
        right: List<*>,
    ): Boolean {
        if (left.size != right.size) return false
        return left.indices.all { index -> callRecursive(left[index] to right[index]) }
    }

    private suspend fun DeepRecursiveScope<Pair<Any?, Any?>, Boolean>.sameEntries(
        left: Map<*, *>,
        right: Map<*, *>,
    ): Boolean {
        if (left.size != right.size) return false
        return left.entries.all { [key, value] -> right.containsKey(key) && callRecursive(value to right[key]) }
    }

    private suspend fun DeepRecursiveScope<Any?, Int>.hash(part: Part): Int = when (part) {
        is Part.Whole -> part.items.fold(SEED) { hash, item -> FACTOR * hash + callRecursive(item) }
        is Part.Keyed -> part.entries.entries.sumOf { [key, value] -> key.hashCode() xor callRecursive(value) }
        is Part.Leaf -> part.value.hashCode()
    }

    private suspend fun DeepRecursiveScope<Value, String>.text(value: Value): String = when (value) {
        is Value.Sequence -> sequenceText(value)
        is Value.Mapping -> mappingText(value)
        is Value.Null, is Value.Flag, is Value.Number, is Value.Text -> value.toString()
    }

    private suspend fun DeepRecursiveScope<Value, String>.sequenceText(sequence: Value.Sequence): String {
        val items = sequence.items.map { item -> callRecursive(item) }
        return items.joinToString(prefix = "[", postfix = "]")
    }

    private suspend fun DeepRecursiveScope<Value, String>.mappingText(mapping: Value.Mapping): String {
        val entries = mapping.entries.map { [key, item] -> "${SafeText.quoted(key)}=${callRecursive(item)}" }
        return entries.joinToString(prefix = "{", postfix = "}")
    }

    private sealed interface Part {
        class Whole(val type: KClass<*>, val items: List<*>) : Part

        class Keyed(val type: KClass<*>, val entries: Map<*, *>) : Part

        class Leaf(val value: Any?) : Part
    }
}
