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

/**
 * Why a call was refused.
 *
 * @since 2.3.0
 */
public enum class Refusal {
    /**
     * The approval policy forbids the tool.
     *
     * @since 2.3.0
     */
    Forbidden,

    /**
     * The tool needs an approval and the application set up nobody who could give one.
     *
     * @since 2.3.0
     */
    NoApprover,

    /**
     * The approval was asked for and not given.
     *
     * @since 2.3.0
     */
    NotApproved,

    /**
     * The approval came too late, was used already or belongs to another call.
     *
     * @since 2.3.0
     */
    ApprovalExpired,

    /**
     * An interceptor refused the call.
     *
     * @since 2.3.0
     */
    Intercepted,

    /**
     * Calls led to calls more often than allowed, such as two servers that call each other.
     *
     * @since 2.3.0
     */
    TooDeep,
}
