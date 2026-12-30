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
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

/**
 * How a call of a catalog ended. Immutable.
 *
 * @param R what the call answers, such as [com.davils.kapi.mcp.core.reply.ToolReply].
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface CallOutcome<out R : Any> {
    /**
     * The call was served.
     *
     * @param R what the call answers.
     * @property reply the answer, which may say that the tool failed or ask questions.
     * @since 2.3.0
     */
    public class Answered<out R : Any>(public val reply: R) : CallOutcome<R> {
        override fun equals(other: Any?): Boolean = other is Answered<*> && reply == other.reply

        override fun hashCode(): Int = reply.hashCode()

        override fun toString(): String = "Answered($reply)"
    }

    /**
     * There is nothing of that name, or the caller may not see it; the outcome does not tell which.
     *
     * @since 2.3.0
     */
    public data object Unknown : CallOutcome<Nothing>

    /**
     * The arguments do not match what was declared. Nothing ran.
     *
     * @param problems what is wrong with them.
     * @since 2.3.0
     */
    public class Invalid(problems: List<ArgumentProblem>) : CallOutcome<Nothing> {
        /**
         * What is wrong with the arguments.
         *
         * @since 2.3.0
         */
        public val problems: List<ArgumentProblem> = problems.immutableList()

        override fun equals(other: Any?): Boolean = other is Invalid && problems == other.problems

        override fun hashCode(): Int = problems.hashCode()

        override fun toString(): String = "Invalid(${problems.size} problems)"
    }

    /**
     * The call was refused. Nothing ran.
     *
     * @property refusal why.
     * @property reason what the caller may read about it, or `null`; it must hold nothing internal.
     * @since 2.3.0
     */
    public class Refused(public val refusal: Refusal, public val reason: String? = null) : CallOutcome<Nothing> {
        override fun equals(other: Any?): Boolean =
            other is Refused && refusal == other.refusal && reason == other.reason

        override fun hashCode(): Int = listOf(refusal, reason).hashCode()

        override fun toString(): String = "Refused($refusal, ${reason?.let(SafeText::quoted) ?: "none"})"
    }

    /**
     * The call could not be served at the moment. For [Unavailability.Withdrawn] it may have run in part, for every
     * other cause nothing ran.
     *
     * @property cause why.
     * @since 2.3.0
     */
    public class Unavailable(public val cause: Unavailability) : CallOutcome<Nothing> {
        override fun equals(other: Any?): Boolean = other is Unavailable && cause == other.cause

        override fun hashCode(): Int = cause.hashCode()

        override fun toString(): String = "Unavailable($cause)"
    }

    /**
     * The call took too long and was ended; it may have run in part.
     *
     * @since 2.3.0
     */
    public data object TimedOut : CallOutcome<Nothing>

    /**
     * What serves the call failed, or answered something its declaration does not allow; it may have run in part.
     *
     * @property failureType the simple name of the type of the failure, never its message. It is meant for logs and
     * not for the caller.
     * @since 2.3.0
     */
    public class Failed(public val failureType: String) : CallOutcome<Nothing> {
        override fun equals(other: Any?): Boolean = other is Failed && failureType == other.failureType

        override fun hashCode(): Int = failureType.hashCode()

        override fun toString(): String = "Failed(${SafeText.text(failureType)})"
    }
}
