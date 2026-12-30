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
import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasIcons
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasSize
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasUri
import com.davils.kapi.mcp.core.internal.UriTemplate
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlinx.serialization.json.JsonObject

private const val TEMPLATE_MESSAGE: String =
    "must be a URI template with {name}, {+name}, {/name} and a last {?first,second} only, with text between two " +
        "variables and every variable once"

/**
 * Everything a client learns about a template of resources. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class TemplateDefinition internal constructor(builder: TemplateBuilder) : Validatable {
    /**
     * The URI template of RFC 6570, unique in a catalog, such as `file:///{+path}` or `orders://{id}{?view}`.
     *
     * A catalog finds the template a URI belongs to, so only expressions that can be read back are allowed: `{name}`
     * for text without `/`, `?` and `#`, `{+name}` for any text, `{/name}` for one more part of a path and, at the
     * end, `{?first,second}` for parts of a query.
     *
     * @since 2.3.0
     */
    public val uriTemplate: String = builder.uriTemplate

    /**
     * The name of the template.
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
     * What the resources of the template hold, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * The media type of every resource of the template, or `null` if it differs.
     *
     * @since 2.3.0
     */
    public val mediaType: String? = builder.mediaType

    /**
     * How a client may treat the resources.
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
     * What the protocol calls `_meta`: data about the template that no part of the protocol defines.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject = builder.metadata

    internal val pattern: UriTemplate? = UriTemplate.parseOrNull(uriTemplate)

    /**
     * The names of the variables, in the order the template holds them.
     *
     * @since 2.3.0
     */
    public val variables: List<String> = pattern?.variables.orEmpty()

    private val fields: List<Any?>
        get() = listOf(uriTemplate, name, title, description, mediaType, annotations, icons, metadata)

    override fun ValidationScope.validate() {
        hasUri(::uriTemplate, uriTemplate)
        if (pattern == null) fail(::uriTemplate, TEMPLATE_MESSAGE, ContributionViolationCodes.INVALID_URI)
        hasText(::name, name, ContributionLimits.MAX_TITLE_LENGTH)
        title?.let { text -> hasText(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        description?.let { text -> hasText(::description, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        mediaType?.let { text -> hasText(::mediaType, text, ContributionLimits.MAX_TITLE_LENGTH) }
        hasIcons(::icons, icons)
        hasSize(::metadata, metadata)
    }

    /**
     * Compares everything a client learns about the template.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same definition.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is TemplateDefinition && fields == other.fields

    /**
     * Returns the hash code of the definition.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the template.
     *
     * @return the definition as text.
     * @since 2.3.0
     */
    override fun toString(): String = "TemplateDefinition(${SafeText.quoted(uriTemplate)})"
}
