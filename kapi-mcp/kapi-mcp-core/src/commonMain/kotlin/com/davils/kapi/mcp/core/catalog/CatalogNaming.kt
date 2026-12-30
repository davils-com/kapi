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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.internal.DefinitionRules

/**
 * How a catalog names the tools and prompts of its contributions. Immutable.
 *
 * @since 2.3.0
 */
public class CatalogNaming private constructor(private val separator: String?) {
    /**
     * Returns the name something has in the catalog.
     *
     * @param namespace the namespace of the contribution.
     * @param name the name within the contribution.
     * @return the name in the catalog.
     * @since 2.3.0
     */
    public fun nameOf(namespace: String, name: String): String =
        separator?.let { mark -> "$namespace$mark$name" } ?: name

    /**
     * Shows the naming.
     *
     * @return the naming as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CatalogNaming(separator=${separator ?: "none"})"

    /**
     * Holds the namings.
     *
     * @since 2.3.0
     */
    public companion object {
        private const val MAX_SEPARATOR_LENGTH: Int = 4

        /**
         * Keeps the name as it is, for a catalog of one contribution or of contributions that agree on their names. Two
         * contributions with the same name of a tool cannot be in such a catalog together.
         *
         * @since 2.3.0
         */
        public val PLAIN: CatalogNaming = CatalogNaming(null)

        /**
         * Puts the namespace before the name with an underscore between them, such as `files_read`; the default. A
         * namespace holds no underscore, so no two pairs of names lead to the same one, and clients that allow no dot
         * in a name can use it.
         *
         * @since 2.3.0
         */
        public val PREFIXED: CatalogNaming = CatalogNaming("_")

        /**
         * Puts the namespace before the name with [separator] between them.
         *
         * @param separator 1 to 4 underscores, hyphens and dots.
         * @return the naming.
         * @throws IllegalArgumentException if [separator] holds something else.
         * @since 2.3.0
         */
        public fun prefixed(separator: String): CatalogNaming {
            val isMark = separator.none { char -> char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' }
            require(separator.length <= MAX_SEPARATOR_LENGTH && isMark && DefinitionRules.isName(separator)) {
                "A separator holds 1 to $MAX_SEPARATOR_LENGTH underscores, hyphens and dots"
            }
            return CatalogNaming(separator)
        }
    }
}
