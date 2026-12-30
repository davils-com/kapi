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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.orderedCopy
import com.davils.kore.core.text.SafeText

/**
 * How a foreign server is reached. It names the secrets a connection needs and never holds one; the application looks
 * them up where it keeps its secrets. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface RemoteEndpoint {
    /**
     * A server behind an address of HTTP.
     *
     * @property url the address, such as `https://mcp.example.com/mcp`.
     * @param headers header fields every request carries, without any secret.
     * @param secretHeaders header fields whose values are secrets, each with the name of its secret.
     * @since 2.3.0
     */
    public class Http(
        public val url: String,
        headers: Map<String, String> = emptyMap(),
        secretHeaders: Map<String, String> = emptyMap(),
    ) : RemoteEndpoint {
        /**
         * Header fields every request carries, without any secret.
         *
         * @since 2.3.0
         */
        public val headers: Map<String, String> = headers.orderedCopy()

        /**
         * Header fields whose values are secrets, each with the name of its secret.
         *
         * @since 2.3.0
         */
        public val secretHeaders: Map<String, String> = secretHeaders.orderedCopy()

        private val fields: List<Any?> get() = listOf(url, headers, secretHeaders)

        override fun equals(other: Any?): Boolean = other is Http && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Http(${SafeText.quoted(url)})"
    }

    /**
     * A program that is started and talked to over its standard input and output. It runs with the rights of the
     * application, so an application asks a person before it starts one.
     *
     * @property executable the program, best its absolute path.
     * @param arguments its arguments, without any secret, because other programs of the machine can read them.
     * @param variables its environment variables, without any secret. It gets no other variable.
     * @param secretVariables environment variables whose values are secrets, each with the name of its secret.
     * @property workingDirectory the directory it starts in, or `null` for that of the application.
     * @since 2.3.0
     */
    public class Process(
        public val executable: String,
        arguments: List<String> = emptyList(),
        variables: Map<String, String> = emptyMap(),
        secretVariables: Map<String, String> = emptyMap(),
        public val workingDirectory: String? = null,
    ) : RemoteEndpoint {
        /**
         * The arguments of the program.
         *
         * @since 2.3.0
         */
        public val arguments: List<String> = arguments.immutableList()

        /**
         * The environment variables of the program, without any secret.
         *
         * @since 2.3.0
         */
        public val variables: Map<String, String> = variables.orderedCopy()

        /**
         * Environment variables whose values are secrets, each with the name of its secret.
         *
         * @since 2.3.0
         */
        public val secretVariables: Map<String, String> = secretVariables.orderedCopy()

        private val fields: List<Any?>
            get() = listOf(executable, arguments, variables, secretVariables, workingDirectory)

        override fun equals(other: Any?): Boolean = other is Process && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Process(${SafeText.quoted(executable)}, ${arguments.size} arguments)"
    }
}
