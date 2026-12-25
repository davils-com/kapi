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

package com.davils.kapi.runtime.core.path.internal

private const val OPEN: Char = '{'

private const val CLOSE: Char = '}'

internal data class SegmentPart(val isName: Boolean, val text: String) {
    companion object {
        fun allOf(segment: String): List<SegmentPart>? {
            val pieces = segment.split(OPEN)
            val start = listOf(SegmentPart(isName = false, text = pieces.first()))
            val opened = pieces.drop(1).map(::partsOf)
            val parts = (start + opened.flatten()).filter { part -> part.isName || part.text.isNotEmpty() }
            val isPaired = CLOSE !in pieces.first() && opened.none(List<SegmentPart>::isEmpty)
            val isApart = parts.zipWithNext().none { [first, second] -> first.isName && second.isName }
            return parts.takeIf { isPaired && isApart }
        }

        private fun partsOf(piece: String): List<SegmentPart> {
            val name = piece.substringBefore(CLOSE, missingDelimiterValue = "")
            val rest = piece.substringAfter(CLOSE, missingDelimiterValue = "")
            val parts = listOf(SegmentPart(isName = true, text = name), SegmentPart(isName = false, text = rest))
            return parts.takeIf { name.isNotEmpty() && CLOSE !in rest }.orEmpty()
        }
    }
}
