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

import com.davils.kapi.mcp.core.internal.DefinitionRules
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

/**
 * An icon a client may show next to a tool, a resource or a prompt. The client loads it, so an icon of a foreign server
 * is a request to an address that server chose. Immutable.
 *
 * @property uri where the icon lies, an `https:` or `data:` URI.
 * @property mediaType the media type, such as `image/png`, or `null`.
 * @param sizes the sizes, such as `48x48` or `any`; empty if unknown.
 * @property theme the theme the icon is made for, `light` or `dark`, or `null` for both.
 * @throws IllegalArgumentException if [uri] is no `https:` or `data:` URI or longer than
 * [com.davils.kapi.mcp.core.ContributionLimits.MAX_URI_LENGTH].
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class Icon(
    public val uri: String,
    public val mediaType: String? = null,
    sizes: List<String> = emptyList(),
    public val theme: IconTheme? = null,
) {
    /**
     * The sizes, such as `48x48` or `any`; empty if unknown.
     *
     * @since 2.3.0
     */
    public val sizes: List<String> = sizes.immutableList()

    private val fields: List<Any?> get() = listOf(uri, mediaType, sizes, theme)

    init {
        val isAllowed = schemes.any { scheme -> uri.startsWith(prefix = scheme, ignoreCase = true) }
        require(isAllowed && DefinitionRules.isUri(uri)) { "An icon needs an https: or data: URI within the limits" }
    }

    /**
     * Compares the address, the type, the sizes and the theme.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same icon.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is Icon && fields == other.fields

    /**
     * Returns the hash code of the icon.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the start of the address and the type.
     *
     * @return the icon as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "Icon(${SafeText.quoted(uri)}, mediaType=${mediaType?.let(SafeText::text) ?: "none"})"

    private companion object {
        val schemes: List<String> = listOf("https:", "data:")
    }
}
