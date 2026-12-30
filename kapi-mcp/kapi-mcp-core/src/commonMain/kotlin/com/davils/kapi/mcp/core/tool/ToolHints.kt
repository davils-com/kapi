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

import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * What a tool says about its effects. A tool that says nothing counts as one that changes and destroys things in the
 * outside world, as the protocol sets it.
 *
 * Hints describe, they enforce nothing. An approval relies on them only for a contribution with
 * [com.davils.kapi.mcp.core.Contribution.hasTrustedHints]. Immutable.
 *
 * @since 2.3.0
 */
public class ToolHints internal constructor(builder: ToolHintsBuilder) : Validatable {
    /**
     * Whether the tool changes nothing.
     *
     * @since 2.3.0
     */
    public val isReadOnly: Boolean = builder.isReadOnly

    /**
     * Whether the tool may delete or overwrite something; always `false` for a read-only tool.
     *
     * @since 2.3.0
     */
    public val isDestructive: Boolean = builder.isDestructive ?: !isReadOnly

    /**
     * Whether a second call with the same arguments changes nothing more.
     *
     * @since 2.3.0
     */
    public val isIdempotent: Boolean = builder.isIdempotent ?: isReadOnly

    /**
     * Whether the tool reaches things outside of the application, such as the web.
     *
     * @since 2.3.0
     */
    public val isOpenWorld: Boolean = builder.isOpenWorld

    private val fields: List<Any?> get() = listOf(isReadOnly, isDestructive, isIdempotent, isOpenWorld)

    override fun ValidationScope.validate() {
        if (isReadOnly && isDestructive) {
            fail(::isDestructive, "cannot be set on a read-only tool", ContributionViolationCodes.CONTRADICTION)
        }
    }

    /**
     * Compares every hint.
     *
     * @param other the object to compare with.
     * @return whether [other] holds the same hints.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is ToolHints && fields == other.fields

    /**
     * Returns the hash code of the hints.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows every hint.
     *
     * @return the hints as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ToolHints(isReadOnly=$isReadOnly, isDestructive=$isDestructive, " +
        "isIdempotent=$isIdempotent, isOpenWorld=$isOpenWorld)"
}
