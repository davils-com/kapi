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

package com.davils.kapi.mcp.core.approval

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * The answer to an [ApprovalRequest]. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface ApprovalDecision {
    /**
     * The call may run, once and with these arguments.
     *
     * @property by who approved it, for the audit, or `null`.
     * @since 2.3.0
     */
    public class Approved(public val by: String? = null) : ApprovalDecision {
        override fun equals(other: Any?): Boolean = other is Approved && by == other.by

        override fun hashCode(): Int = by.hashCode()

        override fun toString(): String = "Approved(by=${by?.let(SafeText::quoted) ?: "none"})"
    }

    /**
     * The call does not run.
     *
     * @property reason what the caller may read about it, or `null`.
     * @since 2.3.0
     */
    public class Rejected(public val reason: String? = null) : ApprovalDecision {
        override fun equals(other: Any?): Boolean = other is Rejected && reason == other.reason

        override fun hashCode(): Int = reason.hashCode()

        override fun toString(): String = "Rejected(${reason?.let(SafeText::quoted) ?: "none"})"
    }

    /**
     * The person at the client decides. The call ends with a question, and the client calls again with the answer.
     *
     * This is no independent approval: the client shows the question and sends the answer, so a client that wants to
     * can approve its own calls. It protects a person from a model, not a system from a client. The question shows all
     * arguments; a call whose arguments have more than 900 characters is refused, because nobody approves what they do
     * not see.
     *
     * @since 2.3.0
     */
    public data object AskCaller : ApprovalDecision
}
