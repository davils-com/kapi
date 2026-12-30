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

import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.tool.ToolCall

/**
 * Takes part in calls of tools: it may look at a call, change its arguments, refuse it, answer it or change the
 * answer.
 *
 * Interceptors run after the arguments were checked and before the approval, so a person approves the arguments the
 * tool really gets. An interceptor can neither skip the approval nor turn a call into one of another tool. One that
 * throws refuses the call. Those of the application run first, then those of the contributions by their namespace.
 *
 * @since 2.3.0
 */
public fun interface CallInterceptor {
    /**
     * Takes part in [call].
     *
     * @param call the call.
     * @param next goes on with the call and returns its outcome. Every use asks for approval again.
     * @return the outcome of the call.
     * @since 2.3.0
     */
    public suspend fun intercept(
        call: ToolCall,
        next: suspend (ToolCall) -> CallOutcome<ToolReply>,
    ): CallOutcome<ToolReply>
}
