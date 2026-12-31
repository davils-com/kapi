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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kore.core.annotation.DavilsInternal

/**
 * What a result says it is.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ResultTypes {
    /**
     * The member of a result that says what it is.
     *
     * @since 2.3.0
     */
    public const val MEMBER: String = "resultType"

    /**
     * The whole result.
     *
     * @since 2.3.0
     */
    public const val COMPLETE: String = "complete"

    /**
     * Questions that must be answered before there is a result.
     *
     * @since 2.3.0
     */
    public const val INPUT_REQUIRED: String = "input_required"

    /**
     * A task that has the result later.
     *
     * @since 2.3.0
     */
    public const val TASK: String = "task"
}
