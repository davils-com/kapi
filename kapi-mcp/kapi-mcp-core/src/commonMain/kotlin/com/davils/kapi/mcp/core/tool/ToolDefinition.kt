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

package com.davils.kapi.mcp.core.tool

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasIcons
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasName
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasSchema
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasSize
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlinx.serialization.json.JsonObject

/**
 * Everything a client learns about a tool. Two definitions are equal if a client cannot tell them apart, which is how
 * an approval notices a tool that changed. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ToolDefinition internal constructor(builder: ToolBuilder) : Validatable {
    /**
     * The name within its contribution, 1 to [ContributionLimits.MAX_NAME_LENGTH] letters, digits, underscores,
     * hyphens and dots. A catalog shows it under the name its naming makes of it.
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
     * What the tool does and when to use it, written for the model, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * The JSON Schema 2020-12 of the arguments, whose root describes an object.
     *
     * @since 2.3.0
     */
    public val input: JsonObject = builder.input

    /**
     * The JSON Schema 2020-12 of the structured result, whose root describes an object, or `null`.
     *
     * @since 2.3.0
     */
    public val output: JsonObject? = builder.output

    /**
     * What the tool says about its effects.
     *
     * @since 2.3.0
     */
    public val hints: ToolHints = builder.hints

    /**
     * Whether every call needs an approval, even one the policy of the catalog would let run at once. A policy that
     * forbids the tool still does.
     *
     * @since 2.3.0
     */
    public val isApprovalRequired: Boolean = builder.isApprovalRequired

    /**
     * The icons a client may show.
     *
     * @since 2.3.0
     */
    public val icons: List<Icon> = builder.icons.immutableList()

    /**
     * What the protocol calls `_meta`: data about the tool that no part of the protocol defines.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject = builder.metadata

    private val fields: List<Any?>
        get() = listOf(name, title, description, input, output, hints, isApprovalRequired, icons, metadata)

    override fun ValidationScope.validate() {
        hasName(::name, name)
        title?.let { text -> hasText(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        description?.let { text -> hasText(::description, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        hasSchema(::input, input)
        output?.let { schema -> hasSchema(::output, schema) }
        hasIcons(::icons, icons)
        hasSize(::metadata, metadata)
    }

    /**
     * Compares everything a client learns about the tool.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same definition.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is ToolDefinition && fields == other.fields

    /**
     * Returns the hash code of the definition.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name and the hints.
     *
     * @return the definition as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ToolDefinition($name, $hints)"
}
