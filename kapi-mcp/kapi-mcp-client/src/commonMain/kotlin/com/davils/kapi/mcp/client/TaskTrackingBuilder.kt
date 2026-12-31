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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Declares [TaskTracking]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class TaskTrackingBuilder internal constructor() : ValidatingBuilder<TaskTracking>() {
    override val subject: String get() = "task tracking"

    /**
     * See [TaskTracking.isEnabled]; `true` by default. Otherwise a server has to finish a call while the request is
     * open.
     *
     * @since 2.3.0
     */
    public var isEnabled: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskTracking.timeout]; 1 hour by default, at most [TaskTracking.MAX_TIMEOUT].
     *
     * @since 2.3.0
     */
    public var timeout: Duration = 1.hours
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskTracking.pollInterval]; 1 second by default.
     *
     * @since 2.3.0
     */
    public var pollInterval: Duration = 1.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskTracking.minPollInterval]; 200 milliseconds by default.
     *
     * @since 2.3.0
     */
    public var minPollInterval: Duration = 200.milliseconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskTracking.maxPollInterval]; 30 seconds by default.
     *
     * @since 2.3.0
     */
    public var maxPollInterval: Duration = 30.seconds
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): TaskTracking = TaskTracking(this)
}
