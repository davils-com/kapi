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

package com.davils.kapi.spec.core.diagnostic

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kore.core.annotation.DavilsInternal

private const val HASH_FACTOR: Int = 31

/**
 * A place in a document as a link to the place above it, so that a reading that visits every value of a document
 * holds one token per value instead of a copy of the whole path to it.
 *
 * [pointer] builds the JSON Pointer when it is asked for. Places are ordered by their depth and then by their tokens
 * from the last to the first, which is a total order without a meaning of its own; comparing two places costs at most
 * their depth and builds no text. Places are immutable and safe to share between threads.
 *
 * @property parent the place above this one, or `null` for the root of a document.
 * @property token the last token of the JSON Pointer, or `null` for the root of a document.
 * @since 2.1.0
 */
@DavilsInternal
public class Place private constructor(
    public val parent: Place?,
    public val token: String?,
    private val depth: Int,
) : Comparable<Place> {
    private val upwards: Sequence<Place> get() = generateSequence(this, Place::parent)

    private val tokens: List<String> get() = upwards.mapNotNull(Place::token).toList()

    /**
     * The JSON Pointer to this place, built on every access.
     *
     * @since 2.1.0
     */
    public val pointer: JsonPointer get() = JsonPointer.of(tokens.asReversed())

    /**
     * Returns the place of [token] below this one.
     *
     * @param token the key of a mapping or the index of an item.
     * @return the place.
     * @since 2.1.0
     */
    public fun child(token: String): Place = Place(parent = this, token = token, depth = depth + 1)

    /**
     * Compares the places by their depth and then by their tokens, the last one first.
     *
     * @param other the other place.
     * @return a negative number, zero or a positive number as this place sorts before, with or after [other].
     * @since 2.1.0
     */
    override fun compareTo(other: Place): Int {
        var order = depth.compareTo(other.depth)
        var left: Place? = this
        var right: Place? = other
        while (order == 0 && left !== right) {
            order = left?.token.orEmpty().compareTo(right?.token.orEmpty())
            left = left?.parent
            right = right?.parent
        }
        return order
    }

    override fun equals(other: Any?): Boolean = other is Place && compareTo(other) == 0

    override fun hashCode(): Int = tokens.fold(depth) { hash, token -> HASH_FACTOR * hash + token.hashCode() }

    override fun toString(): String = pointer.toString()

    /**
     * Creates places.
     *
     * @since 2.1.0
     */
    public companion object {
        /**
         * The root of a document.
         *
         * @since 2.1.0
         */
        public val ROOT: Place = Place(parent = null, token = null, depth = 0)

        /**
         * Returns the place [pointer] leads to.
         *
         * @param pointer the JSON Pointer.
         * @return the place.
         * @since 2.1.0
         */
        public fun of(pointer: JsonPointer): Place = pointer.tokens.fold(ROOT, Place::child)
    }
}
