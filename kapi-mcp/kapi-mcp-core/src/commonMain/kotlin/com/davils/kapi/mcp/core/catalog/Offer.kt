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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * Something a catalog offers: a definition under the name it has there and the contribution it came from. Immutable.
 *
 * @param D the kind of the definition, such as [com.davils.kapi.mcp.core.tool.ToolDefinition].
 * @property name the name in the catalog: for a tool and a prompt what the naming of the catalog makes of its name, for
 * a resource its URI, for a template its URI template and for a server its name with its namespace.
 * @property namespace the namespace of the contribution.
 * @property definition what the contribution declared.
 * @property hasTrustedHints see [com.davils.kapi.mcp.core.Contribution.hasTrustedHints].
 * @since 2.3.0
 */
public class Offer<out D : Any> internal constructor(
    public val name: String,
    public val namespace: String,
    public val definition: D,
    public val hasTrustedHints: Boolean,
) {
    private val fields: List<Any?> get() = listOf(name, namespace, definition, hasTrustedHints)

    /**
     * Compares the name, the namespace and the definition.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same offer.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is Offer<*> && fields == other.fields

    /**
     * Returns the hash code of the offer.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name and the namespace.
     *
     * @return the offer as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "Offer(${SafeText.text(name)}, $namespace)"
}
