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

package com.davils.kapi.mcp.operation

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.annotation.DavilsDsl

private const val DEFAULT_FAILURE_LENGTH: Int = 8_192
private const val MAX_FAILURE_LENGTH: Int = 1_048_576
private const val STATUS_CLASS: Int = 100
private const val CLIENT_ERROR: Int = 4

/**
 * Configures how the operations of an API become tools of a contribution.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class OperationsBuilder internal constructor() {
    internal var selection: (OperationTool) -> Boolean = { true }
        private set
    internal var isFailureShown: (Int) -> Boolean = { status -> status / STATUS_CLASS == CLIENT_ERROR }
        private set

    /**
     * The codecs that read the JSON of an answer within their limits.
     *
     * @since 2.3.0
     */
    public var codecs: Codecs = Codecs.Default

    /**
     * The most characters of the content of a failed answer the model sees.
     *
     * @since 2.3.0
     */
    public var maxFailureLength: Int = DEFAULT_FAILURE_LENGTH
        set(value) {
            require(value in 0..MAX_FAILURE_LENGTH) { "A failure shows between 0 and $MAX_FAILURE_LENGTH characters" }
            field = value
        }

    /**
     * Keeps only the tools [selection] accepts; every one by default.
     *
     * @param selection tells whether a tool is contributed.
     * @since 2.3.0
     */
    public fun select(selection: (tool: OperationTool) -> Boolean) {
        this.selection = selection
    }

    /**
     * Decides which failed answers show their content to the model. By default those with a status from 400 to 499 do,
     * because they tell what was wrong with the arguments; the content of a failed server may hold its internals.
     *
     * @param isShown tells for a status whether the content is shown.
     * @since 2.3.0
     */
    public fun showFailures(isShown: (status: Int) -> Boolean) {
        isFailureShown = isShown
    }
}
