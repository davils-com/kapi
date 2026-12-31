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

package com.davils.kapi.mcp.protocol.core.message

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement

/**
 * Why a request has no result. Immutable.
 *
 * @property code one of [ErrorCodes], or a code of the other side.
 * @property message what is wrong, for a developer; never holds the text of an exception.
 * @property data more about it, or `null`.
 * @since 2.3.0
 */
@DavilsInternal
public class ProtocolFailure(
    public val code: Int,
    public val message: String,
    public val data: JsonElement? = null,
) {
    private val fields: List<Any?> get() = listOf(code, message, data)

    override fun equals(other: Any?): Boolean = other is ProtocolFailure && fields == other.fields

    override fun hashCode(): Int = fields.hashCode()

    override fun toString(): String = "ProtocolFailure($code)"

    /**
     * Makes the common failures.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * What a client learns about a failure inside the server.
         *
         * @since 2.3.0
         */
        public val INTERNAL: ProtocolFailure = ProtocolFailure(ErrorCodes.INTERNAL, "The request failed")

        /**
         * Returns the failure of parameters that are not those of their method.
         *
         * @param message what is wrong with them.
         * @param data more about it, or `null`.
         * @return the failure.
         * @since 2.3.0
         */
        public fun invalidParams(message: String, data: JsonElement? = null): ProtocolFailure =
            ProtocolFailure(ErrorCodes.INVALID_PARAMS, message, data)
    }
}
