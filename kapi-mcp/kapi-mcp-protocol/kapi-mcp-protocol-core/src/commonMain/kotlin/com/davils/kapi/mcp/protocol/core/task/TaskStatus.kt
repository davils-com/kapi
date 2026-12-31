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

package com.davils.kapi.mcp.protocol.core.task

import com.davils.kore.core.annotation.DavilsInternal

/**
 * How far a task is.
 *
 * @property text its name in a message.
 * @property isFinal whether nothing changes afterwards.
 * @since 2.3.0
 */
@DavilsInternal
public enum class TaskStatus(public val text: String, public val isFinal: Boolean) {
    /**
     * It runs.
     *
     * @since 2.3.0
     */
    Working("working", isFinal = false),

    /**
     * It waits for answers of the user.
     *
     * @since 2.3.0
     */
    InputRequired("input_required", isFinal = false),

    /**
     * It has a result, which may say that the tool failed.
     *
     * @since 2.3.0
     */
    Completed("completed", isFinal = true),

    /**
     * It ended with an error of the protocol.
     *
     * @since 2.3.0
     */
    Failed("failed", isFinal = true),

    /**
     * The client ended it.
     *
     * @since 2.3.0
     */
    Cancelled("cancelled", isFinal = true),
}
