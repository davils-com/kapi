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

package com.davils.kapi.runtime.core.path

import com.davils.kapi.runtime.core.internal.PercentCoding
import com.davils.kore.core.annotation.DavilsInternal

private const val SLASH: String = "/"

/**
 * Splits raw paths into their segments and decodes their values.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object PathSegments {
    /**
     * Splits [path] at its slashes, without the empty segments before the first and after the last one.
     *
     * @param path the raw path, such as `/files/a%2Fb`.
     * @return the raw segments, or `null` if one in the middle is empty, as in `/users//sessions`: a router that skips
     * it would read the segment after it as the one before.
     * @since 2.1.0
     */
    public fun of(path: String): List<String>? {
        val inner = path.removePrefix(SLASH).removeSuffix(SLASH)
        val isGap = path.length > 1 && inner.isEmpty()
        val segments = inner.split(SLASH).takeUnless { inner.isEmpty() }
        val isEmptyInside = segments?.any(String::isEmpty) == true
        return segments.orEmpty().takeUnless { isGap || isEmptyInside }
    }

    /**
     * Percent-decodes [raw], a value of a path.
     *
     * @param raw the raw value.
     * @return the value, or `null` if it is no percent-encoded UTF-8.
     * @since 2.1.0
     */
    public fun decodeOrNull(raw: String): String? = PercentCoding.decode(raw)
}
