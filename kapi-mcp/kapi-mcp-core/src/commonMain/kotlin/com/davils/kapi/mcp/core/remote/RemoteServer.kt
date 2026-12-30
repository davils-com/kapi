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

package com.davils.kapi.mcp.core.remote

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasName
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * A foreign server a contribution asks the application to connect. It is a wish and no connection: the application
 * decides whether it connects, asks a person where that is due and brings the secrets. Immutable.
 *
 * @since 2.3.0
 */
public class RemoteServer internal constructor(builder: RemoteServerBuilder) : Validatable {
    /**
     * The name within its contribution, by the rules of the name of a tool.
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
     * What the server offers, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * How the server is reached.
     *
     * @since 2.3.0
     */
    public val endpoint: RemoteEndpoint = builder.endpoint ?: RemoteEndpoint.Http("")

    private val isReachable: Boolean = builder.endpoint != null

    private val fields: List<Any?> get() = listOf(name, title, description, endpoint)

    override fun ValidationScope.validate() {
        hasName(::name, name)
        title?.let { text -> hasText(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        description?.let { text -> hasText(::description, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        if (!isReachable) {
            fail(::endpoint, "must be set to how the server is reached", ContributionViolationCodes.MISSING_HANDLER)
        }
    }

    /**
     * Compares the name, the texts and how the server is reached.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same server.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is RemoteServer && fields == other.fields

    /**
     * Returns the hash code of the server.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name and how the server is reached.
     *
     * @return the server as text.
     * @since 2.3.0
     */
    override fun toString(): String = "RemoteServer($name, $endpoint)"
}
