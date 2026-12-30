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

package com.davils.kapi.mcp.core.prompt

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasIcons
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasName
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasSize
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.unique
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.serialization.json.JsonObject

private const val ARGUMENTS_MESSAGE: String = "must hold at most ${ContributionLimits.MAX_PARAMETERS} arguments"

/**
 * Everything a client learns about a prompt. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class PromptDefinition internal constructor(builder: PromptBuilder) : Validatable {
    /**
     * The name within its contribution, 1 to [ContributionLimits.MAX_NAME_LENGTH] letters, digits, underscores,
     * hyphens and dots.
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
     * What the prompt is for, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * The arguments, in the order they were declared.
     *
     * @since 2.3.0
     */
    public val arguments: List<PromptArgument> = builder.arguments.immutableList()

    /**
     * The icons a client may show.
     *
     * @since 2.3.0
     */
    public val icons: List<Icon> = builder.icons.immutableList()

    /**
     * What the protocol calls `_meta`: data about the prompt that no part of the protocol defines.
     *
     * @since 2.3.0
     */
    public val metadata: JsonObject = builder.metadata

    private val fields: List<Any?> get() = listOf(name, title, description, arguments, icons, metadata)

    override fun ValidationScope.validate() {
        hasName(::name, name)
        title?.let { text -> hasText(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        description?.let { text -> hasText(::description, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        unique(::arguments, arguments) { argument -> argument.name }
        if (arguments.size > ContributionLimits.MAX_PARAMETERS) {
            fail(::arguments, ARGUMENTS_MESSAGE, ViolationCode.TOO_MANY)
        }
        hasIcons(::icons, icons)
        hasSize(::metadata, metadata)
    }

    /**
     * Compares everything a client learns about the prompt.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same definition.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is PromptDefinition && fields == other.fields

    /**
     * Returns the hash code of the definition.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name and the arguments.
     *
     * @return the definition as text.
     * @since 2.3.0
     */
    override fun toString(): String = "PromptDefinition($name, $arguments)"
}
