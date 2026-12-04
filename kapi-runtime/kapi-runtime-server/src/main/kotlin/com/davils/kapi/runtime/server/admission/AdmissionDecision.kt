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

package com.davils.kapi.runtime.server.admission

import com.davils.kapi.runtime.server.internal.HeaderChecks

private const val FIRST_REFUSAL: Int = 400

private const val LAST_REFUSAL: Int = 599

private const val HASH_FACTOR: Int = 31

/**
 * What an [OperationAdmission] decided about a request: [Admitted] with a permit, or [Rejected] with the status and
 * header fields of the answer.
 *
 * A decision is immutable.
 *
 * @since 1.3.0
 */
public sealed interface AdmissionDecision {
    /**
     * The request is served, holding [permit] until its reply is written.
     *
     * Two decisions are equal when they hold the same permit.
     *
     * @property permit the permit, which the server ends exactly once.
     * @since 1.3.0
     */
    public class Admitted(public val permit: AdmissionPermit) : AdmissionDecision {
        override fun equals(other: Any?): Boolean = other is Admitted && permit === other.permit

        override fun hashCode(): Int = permit.hashCode()

        override fun toString(): String = "Admitted"
    }

    /**
     * The request is answered at once with [status] and [headers], such as `503` with a `Retry-After`, and a problem
     * with the code [com.davils.kapi.runtime.server.problem.ServerCodes.NOT_ADMITTED]; its body is never read.
     *
     * Every header field has a token as its name and a value without control characters and of at most 65,536
     * characters, and none is a field the server writes itself, such as `Content-Type`, so no decision can inject a
     * field or split the response.
     *
     * @property status the status, from 400 to 599.
     * @param headers the header fields in order, at most [MAX_HEADERS]; a name may repeat.
     * @throws IllegalArgumentException if [status] lies outside 400 to 599, there are more than [MAX_HEADERS] header
     * fields, or a header field is malformed or written by the server.
     * @since 1.3.0
     */
    public class Rejected(
        public val status: Int,
        headers: List<Pair<String, String>> = emptyList(),
    ) : AdmissionDecision {
        /**
         * The header fields in order.
         *
         * @since 1.3.0
         */
        public val headers: List<Pair<String, String>> = headers.toList()

        init {
            val isRefusal = status in FIRST_REFUSAL..LAST_REFUSAL
            require(isRefusal) { "A rejection has a status from 400 to 599, but was $status" }
            require(this.headers.size <= MAX_HEADERS) { "A rejection has at most $MAX_HEADERS header fields" }
            this.headers.forEach { (name, value) -> HeaderChecks.requireField(name, value) }
        }

        override fun equals(other: Any?): Boolean =
            other is Rejected && status == other.status && headers == other.headers

        override fun hashCode(): Int = status * HASH_FACTOR + headers.hashCode()

        override fun toString(): String = "Rejected($status, headers=${headers.size})"

        /**
         * The limits of a rejection.
         *
         * @since 1.3.0
         */
        public companion object {
            /**
             * The most header fields of a rejection: 16.
             *
             * @since 1.3.0
             */
            public const val MAX_HEADERS: Int = 16
        }
    }
}
