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

package com.davils.kapi.runtime.core.path

import com.davils.kapi.runtime.core.internal.PercentCoding
import com.davils.kapi.runtime.core.parameter.internal.UriEncoding
import com.davils.kapi.runtime.core.path.internal.SegmentMatcher
import com.davils.kapi.runtime.core.path.internal.SegmentPart
import com.davils.kapi.runtime.core.path.internal.SegmentSpelling
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * One segment of a [PathTemplate], such as `pets`, `{id}` or `{name}.{kind}`.
 *
 * Two segments are equal if they were written the same way.
 *
 * @property text the segment as it was written.
 * @since 2.1.0
 */
@DavilsInternal
public class PathSegment private constructor(public val text: String, parts: List<SegmentPart>) {
    private val fixed: String = PercentCoding.decode(text) ?: text

    private val spelled: SegmentMatcher = SegmentMatcher(parts, SegmentSpelling::cells)

    private val decoded: SegmentMatcher = SegmentMatcher(parts) { literal -> PercentCoding.decode(literal) ?: literal }

    /**
     * The names of the parameters in their order.
     *
     * @since 2.1.0
     */
    public val names: List<String> = parts.filter(SegmentPart::isName).map(SegmentPart::text)

    /**
     * How closely the segment describes what it matches: the highest for one without a parameter, and zero for one that
     * is nothing but a parameter. Of two templates that match, the one with the closer first segment is meant.
     *
     * @since 2.1.0
     */
    public val closeness: Int = Int.MAX_VALUE.takeIf { names.isEmpty() }
        ?: parts.filterNot(SegmentPart::isName).sumOf { part -> part.text.length }

    /**
     * Matches [raw], a segment as it was sent.
     *
     * @param raw the raw segment.
     * @return the names of the parameters with their raw values, none for a segment without a parameter, or `null` if
     * the segment does not match.
     * @since 2.1.0
     */
    public fun match(raw: String): List<Pair<String, String>>? {
        if (names.isEmpty()) return emptyList<Pair<String, String>>().takeIf { PercentCoding.decode(raw) == fixed }
        val values = spelled.match(SegmentSpelling.cells(raw))
        return values?.map { [name, value] -> name to SegmentSpelling.text(value) } ?: matchDecoded(raw)
    }

    override fun equals(other: Any?): Boolean = other is PathSegment && text == other.text

    override fun hashCode(): Int = text.hashCode()

    override fun toString(): String = SafeText.text(text)

    private fun matchDecoded(raw: String): List<Pair<String, String>>? {
        val values = PercentCoding.decode(raw)?.let(decoded::match)
        return values?.map { [name, value] -> name to UriEncoding.encode(value) }
    }

    /**
     * Reads segments.
     *
     * @since 2.1.0
     */
    @DavilsInternal
    public companion object {
        /**
         * Reads [text] as a segment.
         *
         * @param text the segment, without a slash.
         * @return the segment, or `null` if it is empty, a brace has no partner, a parameter has no name or two
         * parameters follow each other without a text between them.
         * @since 2.1.0
         */
        public fun parseOrNull(text: String): PathSegment? {
            val parts = SegmentPart.allOf(text)?.takeUnless(List<SegmentPart>::isEmpty)
            return parts?.let { found -> PathSegment(text, found) }
        }
    }
}
