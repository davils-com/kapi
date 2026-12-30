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

package com.davils.kapi.mcp.core.resource

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasIcons
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasSize
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasUri
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.nonNegative
import kotlinx.serialization.json.JsonObject

/**
 * Everything a client learns about a resource before it reads it. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ResourceDefinition internal constructor(builder: ResourceBuilder) : Validatable {
    /**
     * The URI, unique in a catalog, such as `file:///project/README.md` or `orders://open`.
     *
     * @since 2.3.0
     */
    public val uri: String = builder.uri

    /**
     * The name of the resource.
     *
     * @since 2.3.0
     */
    public val name: String = builder.name

    /**
     * The name for people, or `null`.
     *
     * @since 2.3.0
     */
    public val title: String? = builder.title

    /**
     * What the resource holds, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * The media type of the contents, or `null`.
     *
     * @since 2.3.0
     */
    public val mediaType: String? = builder.mediaType

    /**
     * The size of the contents in bytes, or `null` if unknown.
     *
     * @since 2.3.0
     */
    public val size: Long? = builder.size

    /**
     * How a client may treat the resource.
     *
     * @since 2.3.0
     */
    public val annotations: Annotations = builder.annotations

    /**
     * The icons a client may show.
     *
     * @since 2.3.0
     */
    public val icons: List<Icon> = builder.icons.immutableList()

    /**
     * What the protocol calls `_meta`: data about the resource that no part of the protocol defines.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject = builder.metadata

    private val fields: List<Any?>
        get() = listOf(uri, name, title, description, mediaType, size, annotations, icons, metadata)

    override fun ValidationScope.validate() {
        hasUri(::uri, uri)
        hasText(::name, name, ContributionLimits.MAX_TITLE_LENGTH)
        title?.let { text -> hasText(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        description?.let { text -> hasText(::description, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        mediaType?.let { text -> hasText(::mediaType, text, ContributionLimits.MAX_TITLE_LENGTH) }
        size?.let { bytes -> nonNegative(::size, bytes) }
        hasIcons(::icons, icons)
        hasSize(::metadata, metadata)
    }

    /**
     * Compares everything a client learns about the resource.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same definition.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is ResourceDefinition && fields == other.fields

    /**
     * Returns the hash code of the definition.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the URI.
     *
     * @return the definition as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ResourceDefinition(${SafeText.quoted(uri)})"
}
