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
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * An argument of a prompt, whose value is text. Immutable.
 *
 * @since 2.3.0
 */
public class PromptArgument internal constructor(builder: PromptArgumentBuilder) : Validatable {
    /**
     * The name, unique within the prompt.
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
     * What the argument means, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * Whether the prompt is refused without the argument.
     *
     * @since 2.3.0
     */
    public val isRequired: Boolean = builder.isRequired

    private val fields: List<Any?> get() = listOf(name, title, description, isRequired)

    override fun ValidationScope.validate() {
        hasText(::name, name, ContributionLimits.MAX_NAME_LENGTH)
        title?.let { text -> hasText(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        description?.let { text -> hasText(::description, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
    }

    /**
     * Compares everything a client learns about the argument.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same argument.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is PromptArgument && fields == other.fields

    /**
     * Returns the hash code of the argument.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name and whether the argument is required.
     *
     * @return the argument as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "PromptArgument(${SafeText.quoted(name)}, isRequired=$isRequired)"
}
