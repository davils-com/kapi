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

package com.davils.kapi.mcp.core.call

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.Principal
import com.davils.kore.core.text.SafeText

/**
 * Who calls. Immutable.
 *
 * A handler runs as [principal]. Without one it runs as whoever the coroutine that uses the catalog runs as, so a
 * server that serves unknown callers must not run as a principal of its own.
 *
 * @property principal who the server authenticated, or `null` for a caller nobody authenticated, such as a program on
 * the same machine.
 * @property clientName how the client calls itself, or `null`. It is a claim anyone can make and decides nothing.
 * @property clientVersion which version the client claims to be, or `null`.
 * @since 2.3.0
 */
public class Caller(
    public val principal: Principal? = null,
    public val clientName: String? = null,
    public val clientVersion: String? = null,
) {
    private val fields: List<Any?> get() = listOf(principal, clientName, clientVersion)

    internal fun isSameAs(other: Caller): Boolean = identity() == other.identity()

    private fun identity(): List<Any?> = listOf(principal?.id, principal?.kind, principal?.tenant)

    /**
     * Compares the principal and the claims of the client.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same caller.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is Caller && fields == other.fields

    /**
     * Returns the hash code of the caller.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the principal and the name of the client.
     *
     * @return the caller as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String =
        "Caller(principal=${principal ?: "none"}, clientName=${clientName?.let(SafeText::quoted) ?: "none"})"

    /**
     * Holds the caller nobody knows.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * A caller nobody authenticated and that says nothing about itself.
         *
         * @since 2.3.0
         */
        public val ANONYMOUS: Caller = Caller()
    }
}
