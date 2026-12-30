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

package com.davils.kapi.mcp.core.content

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableSet
import kotlin.time.Instant

/**
 * How a client may treat content or a resource. Annotations are hints of whoever wrote them and no security control.
 * Immutable.
 *
 * @param audience whom the content is meant for; empty for everyone.
 * @property priority how important the content is, from `0.0`, optional, to `1.0`, required, or `null`.
 * @property lastModified when the content was changed last, or `null`.
 * @throws IllegalArgumentException if [priority] does not lie between `0.0` and `1.0`.
 * @since 2.3.0
 */
public class Annotations(
    audience: Set<Audience> = emptySet(),
    public val priority: Double? = null,
    public val lastModified: Instant? = null,
) {
    /**
     * Whom the content is meant for; empty for everyone.
     *
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    public val audience: Set<Audience> = audience.immutableSet()

    private val fields: List<Any?> get() = listOf(audience, priority, lastModified)

    init {
        require(priority == null || priority in 0.0..1.0) { "A priority must lie between 0.0 and 1.0" }
    }

    /**
     * Compares every annotation.
     *
     * @param other the object to compare with.
     * @return whether [other] holds the same annotations.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is Annotations && fields == other.fields

    /**
     * Returns the hash code of the annotations.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows every annotation.
     *
     * @return the annotations as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "Annotations(audience=$audience, priority=${priority ?: "none"}, lastModified=${lastModified ?: "none"})"

    /**
     * Holds the empty annotations.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * No annotation at all.
         *
         * @since 2.3.0
         */
        public val EMPTY: Annotations = Annotations()
    }
}
