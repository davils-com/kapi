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

/**
 * Asks whoever approves calls, such as a person in a dialog of the application or a second person in a ticket system.
 *
 * The catalog waits for the answer within its time limit, during which the coroutine of the caller is suspended; it
 * cancels the question when the caller leaves or the time is over. A gate that throws refuses the call.
 *
 * @since 2.3.0
 */
public fun interface ApprovalGate {
    /**
     * Asks for an approval.
     *
     * @param request the call that waits.
     * @return the answer.
     * @since 2.3.0
     */
    public suspend fun decide(request: ApprovalRequest): ApprovalDecision
}
