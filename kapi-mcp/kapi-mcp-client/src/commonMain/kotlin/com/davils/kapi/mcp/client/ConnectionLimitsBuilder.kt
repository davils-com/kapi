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

package com.davils.kapi.mcp.client

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

private const val DEFAULT_MESSAGE_BYTES: Int = 8 * 1_024 * 1_024

private const val DEFAULT_PAGES: Int = 100

private const val DEFAULT_ENTRIES: Int = 1_000

private const val DEFAULT_LIST_LENGTH: Int = 8 * 1_024 * 1_024

private const val DEFAULT_KEPT: Int = 64

private const val DEFAULT_KEPT_LENGTH: Int = 16 * 1_024 * 1_024

private const val DEFAULT_LOG_LENGTH: Int = 64 * 1_024

private const val DEFAULT_REPEATS: Int = 2

private const val DEFAULT_RESUMPTIONS: Int = 5

/**
 * Declares [ConnectionLimits]. Not thread-safe; the limits it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ConnectionLimitsBuilder internal constructor() : ValidatingBuilder<ConnectionLimits>() {
    override val subject: String get() = "connection limits"

    /**
     * See [ConnectionLimits.maxMessageBytes]; 8 MiB by default.
     *
     * @since 2.3.0
     */
    public var maxMessageBytes: Int = DEFAULT_MESSAGE_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxPages]; 100 by default.
     *
     * @since 2.3.0
     */
    public var maxPages: Int = DEFAULT_PAGES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxEntries]; 1,000 by default.
     *
     * @since 2.3.0
     */
    public var maxEntries: Int = DEFAULT_ENTRIES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxListLength]; 8,388,608 by default.
     *
     * @since 2.3.0
     */
    public var maxListLength: Int = DEFAULT_LIST_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxKeptResources]; 64 by default.
     *
     * @since 2.3.0
     */
    public var maxKeptResources: Int = DEFAULT_KEPT
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxKeptLength]; 16,777,216 by default.
     *
     * @since 2.3.0
     */
    public var maxKeptLength: Int = DEFAULT_KEPT_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxLogLength]; 65,536 by default.
     *
     * @since 2.3.0
     */
    public var maxLogLength: Int = DEFAULT_LOG_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxRepeats]; two by default.
     *
     * @since 2.3.0
     */
    public var maxRepeats: Int = DEFAULT_REPEATS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionLimits.maxResumptions]; five by default.
     *
     * @since 2.3.0
     */
    public var maxResumptions: Int = DEFAULT_RESUMPTIONS
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): ConnectionLimits = ConnectionLimits(this)
}
