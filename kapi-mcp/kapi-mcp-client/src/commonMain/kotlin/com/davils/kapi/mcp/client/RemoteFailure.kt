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

package com.davils.kapi.mcp.client

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement

/**
 * Why a server elsewhere did not do what it was asked for. Every text in it that comes from the server is its free
 * choice and never fit for a page or a log as it is.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface RemoteFailure {
    /**
     * The server cannot be reached, or the connection broke off before the answer was there. Whether the server did
     * what it was asked for is unknown.
     *
     * @property reason what went wrong, without any detail of the request.
     * @since 2.3.0
     */
    public class Unreachable(public val reason: String) : RemoteFailure {
        override fun equals(other: Any?): Boolean = other is Unreachable && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Unreachable(${SafeText.text(reason)})"
    }

    /**
     * A header field needs a secret the application does not have.
     *
     * @property name the name of the secret.
     * @since 2.3.0
     */
    public class SecretMissing(public val name: String) : RemoteFailure {
        override fun equals(other: Any?): Boolean = other is SecretMissing && name == other.name

        override fun hashCode(): Int = name.hashCode()

        override fun toString(): String = "SecretMissing(${SafeText.quoted(name)})"
    }

    /**
     * The server knows nobody behind the request: the connection has no login, or the login did not succeed.
     *
     * @param scopes the scopes the server asks for; empty if it names none.
     * @since 2.3.0
     */
    public class LoginRequired(scopes: Set<String> = emptySet()) : RemoteFailure {
        /**
         * The scopes the server asks for; empty if it names none.
         *
         * @since 2.3.0
         */
        public val scopes: Set<String> = scopes.toSet()

        override fun equals(other: Any?): Boolean = other is LoginRequired && scopes == other.scopes

        override fun hashCode(): Int = scopes.hashCode()

        override fun toString(): String = "LoginRequired(${SafeText.text(scopes.joinToString(" "))})"
    }

    /**
     * Whoever is logged in may not do this.
     *
     * @param scopes the scopes the server asks for; empty if it names none.
     * @since 2.3.0
     */
    public class Forbidden(scopes: Set<String> = emptySet()) : RemoteFailure {
        /**
         * The scopes the server asks for; empty if it names none.
         *
         * @since 2.3.0
         */
        public val scopes: Set<String> = scopes.toSet()

        override fun equals(other: Any?): Boolean = other is Forbidden && scopes == other.scopes

        override fun hashCode(): Int = scopes.hashCode()

        override fun toString(): String = "Forbidden(${SafeText.text(scopes.joinToString(" "))})"
    }

    /**
     * The server answered with a status of HTTP that is no success, and without a reason in the terms of the protocol.
     *
     * @property status the status.
     * @since 2.3.0
     */
    public class Rejected(public val status: Int) : RemoteFailure {
        override fun equals(other: Any?): Boolean = other is Rejected && status == other.status

        override fun hashCode(): Int = status

        override fun toString(): String = "Rejected($status)"
    }

    /**
     * The server refused, and says why.
     *
     * @property code the code of the reason, as the protocol or the server defines it.
     * @property message the reason in the words of the server.
     * @property data what the server adds, or `null`.
     * @since 2.3.0
     */
    public class Refused(
        public val code: Int,
        public val message: String,
        public val data: JsonElement? = null,
    ) : RemoteFailure {
        private val fields: List<Any?> get() = listOf(code, message, data)

        override fun equals(other: Any?): Boolean = other is Refused && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Refused($code)"
    }

    /**
     * The server answered with something the protocol does not have.
     *
     * @property reason what is wrong with it.
     * @since 2.3.0
     */
    public class Malformed(public val reason: String) : RemoteFailure {
        override fun equals(other: Any?): Boolean = other is Malformed && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Malformed(${SafeText.text(reason)})"
    }

    /**
     * The server offers nothing of this name, so it was not asked.
     *
     * @property name the name.
     * @since 2.3.0
     */
    public class NotOffered(public val name: String) : RemoteFailure {
        override fun equals(other: Any?): Boolean = other is NotOffered && name == other.name

        override fun hashCode(): Int = name.hashCode()

        override fun toString(): String = "NotOffered(${SafeText.quoted(name)})"
    }

    /**
     * Nobody approved what the server says about this now, so it was not asked. See
     * [PinSettings][com.davils.kapi.mcp.client.pin.PinSettings].
     *
     * @property name the name.
     * @since 2.3.0
     */
    public class Blocked(public val name: String) : RemoteFailure {
        override fun equals(other: Any?): Boolean = other is Blocked && name == other.name

        override fun hashCode(): Int = name.hashCode()

        override fun toString(): String = "Blocked(${SafeText.quoted(name)})"
    }

    /**
     * The server took too long. Whether it did what it was asked for is unknown.
     *
     * @since 2.3.0
     */
    public data object TimedOut : RemoteFailure

    /**
     * The connection was closed by the application.
     *
     * @since 2.3.0
     */
    public data object Closed : RemoteFailure

    /**
     * The server asked for something before it finished, and the application did not answer.
     *
     * @since 2.3.0
     */
    public data object Unanswered : RemoteFailure

    /**
     * The server went on with the call as a task and gave it up. Whether it did what it was asked for is unknown.
     *
     * @since 2.3.0
     */
    public data object Cancelled : RemoteFailure

    /**
     * The server speaks no version the connection may speak, or asks for something the application does not offer.
     *
     * @since 2.3.0
     */
    public data object Unsupported : RemoteFailure
}
