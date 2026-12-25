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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val SLASH: Char = '/'

/**
 * A path template of OpenAPI 3.2 §4.8.2, such as `/files/{name}.{kind}`, matched one way by everything in kapi that
 * routes a path.
 *
 * A segment without a parameter matches every spelling that decodes to it, so a percent-encoded letter does not lead
 * past it. A parameter takes at least one character and never more than its segment, whatever its name is. The values
 * are the raw ones, so a list or an object can be split before it is decoded.
 *
 * @property text the template as it was written.
 * @property segments the segments between the slashes, without the empty one a slash at the end leaves.
 * @since 2.1.0
 */
@DavilsInternal
public class PathTemplate private constructor(public val text: String, public val segments: List<PathSegment>) {
    /**
     * Whether the template ends with a slash.
     *
     * @since 2.1.0
     */
    public val hasTrailingSlash: Boolean = text.endsWith(SLASH)

    /**
     * Matches [path] as a whole.
     *
     * @param path the raw path as it was sent.
     * @return the raw values of the parameters in the order of the template, or `null` if the path does not match.
     * @since 2.1.0
     */
    public fun match(path: String): List<Pair<String, String>>? {
        val isAligned = path.endsWith(SLASH) == hasTrailingSlash
        val sent = PathSegments.of(path)?.takeIf { found -> isAligned && found.size == segments.size }
        return sent?.let(::values)
    }

    /**
     * Matches the end of [path], whose beginning belongs to the routes around the template. A slash at the end of the
     * path is not looked at.
     *
     * @param path the raw path as it was sent.
     * @return the raw values of the parameters in the order of the template, or `null` if the path does not match.
     * @since 2.1.0
     */
    public fun matchEnd(path: String): List<Pair<String, String>>? {
        val sent = PathSegments.of(path)?.takeIf { found -> found.size >= segments.size }
        return sent?.let { found -> values(found.takeLast(segments.size)) }
    }

    override fun equals(other: Any?): Boolean = other is PathTemplate && text == other.text

    override fun hashCode(): Int = text.hashCode()

    override fun toString(): String = "PathTemplate(${SafeText.text(text)})"

    private fun values(sent: List<String>): List<Pair<String, String>>? {
        val matched = segments.zip(sent).mapNotNull { [segment, raw] -> segment.match(raw) }
        return matched.flatten().takeIf { matched.size == segments.size }
    }

    /**
     * Reads templates.
     *
     * @since 2.1.0
     */
    @DavilsInternal
    public companion object {
        /**
         * Reads [text] as a template.
         *
         * @param text the template, starting with a slash.
         * @return the template, or `null` if a segment in the middle is empty, a brace has no partner, a parameter has
         * no name or two parameters follow each other without a text between them, which nothing could tell apart.
         * @since 2.1.0
         */
        public fun parseOrNull(text: String): PathTemplate? {
            val parts = PathSegments.of(text)?.takeIf { text.startsWith(SLASH) } ?: return null
            val segments = parts.mapNotNull(PathSegment::parseOrNull)
            return PathTemplate(text, segments).takeIf { segments.size == parts.size }
        }
    }
}
