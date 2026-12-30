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
 * Takes the progress of a call to its client.
 *
 * @since 2.3.0
 */
public fun interface ProgressSink {
    /**
     * Reports how far the call is.
     *
     * @param done how much is done.
     * @param total how much there is to do, or `null` if unknown.
     * @param message what happens at the moment, or `null`.
     * @since 2.3.0
     */
    public suspend fun report(done: Double, total: Double?, message: String?)
}
