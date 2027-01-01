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

package com.davils.kapi.mcp.testing.approval

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.approval.ApprovalRequest
import com.davils.kapi.mcp.testing.internal.Record

/**
 * An [ApprovalGate] that decides as the test says and keeps every request it was asked about. Safe to use from several
 * coroutines at once. It is test support and never belongs on a production class path.
 *
 * @param answer decides about a request. What it throws refuses the call, as with every gate.
 * @since 2.3.0
 */
public class RecordingApprovals(private val answer: suspend (ApprovalRequest) -> ApprovalDecision) : ApprovalGate {
    private val asked: Record<ApprovalRequest> = Record()

    /**
     * Every request so far, in the order they came.
     *
     * @since 2.3.0
     */
    public val requests: List<ApprovalRequest> get() = asked.entries

    override suspend fun decide(request: ApprovalRequest): ApprovalDecision {
        asked.add(request)
        return answer(request)
    }

    /**
     * Forgets every request so far.
     *
     * @since 2.3.0
     */
    public fun clear() {
        asked.clear()
    }

    override fun toString(): String = "RecordingApprovals(${requests.size} requests)"

    /**
     * Makes the gates most tests need.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Returns a gate that approves every call.
         *
         * @param by who approves, for the audit, or `null`.
         * @return the gate.
         * @since 2.3.0
         */
        public fun approving(by: String? = null): RecordingApprovals =
            RecordingApprovals { ApprovalDecision.Approved(by) }

        /**
         * Returns a gate that rejects every call.
         *
         * @param reason what the caller reads about it, or `null`.
         * @return the gate.
         * @since 2.3.0
         */
        public fun rejecting(reason: String? = null): RecordingApprovals =
            RecordingApprovals { ApprovalDecision.Rejected(reason) }

        /**
         * Returns a gate that hands every question back to the caller.
         *
         * @return the gate.
         * @since 2.3.0
         */
        public fun askingCaller(): RecordingApprovals = RecordingApprovals { ApprovalDecision.AskCaller }
    }
}
