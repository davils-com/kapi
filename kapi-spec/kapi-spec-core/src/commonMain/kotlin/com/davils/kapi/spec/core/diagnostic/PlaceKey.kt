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

import com.davils.kore.core.annotation.DavilsInternal

/**
 * A [place] of a [document] as the key of an ordered map, which finds what was read there without building a text.
 *
 * @property document the document.
 * @property place the place in it.
 * @since 2.1.0
 */
@DavilsInternal
public class PlaceKey(
    public val document: DocumentUri,
    public val place: Place,
) : Comparable<PlaceKey> {
    /**
     * Compares the keys by their place and then by their document.
     *
     * @param other the other key.
     * @return a negative number, zero or a positive number as this key sorts before, with or after [other].
     * @since 2.1.0
     */
    override fun compareTo(other: PlaceKey): Int {
        val places = place.compareTo(other.place)
        if (places != 0) return places
        return document.compareTo(other.document)
    }

    override fun equals(other: Any?): Boolean = other is PlaceKey && compareTo(other) == 0

    override fun hashCode(): Int = place.hashCode()

    override fun toString(): String = "$document#$place"
}
