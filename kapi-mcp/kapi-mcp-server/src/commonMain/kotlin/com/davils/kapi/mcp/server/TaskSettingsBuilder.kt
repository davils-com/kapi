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

package com.davils.kapi.mcp.server

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private const val DEFAULT_TASKS: Int = 1_000

private const val DEFAULT_TASKS_PER_PRINCIPAL: Int = 32

/**
 * Declares [TaskSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class TaskSettingsBuilder internal constructor() : ValidatingBuilder<TaskSettings>() {
    override val subject: String get() = "task settings"

    /**
     * See [TaskSettings.isEnabled]; `true` within [ServerProfileBuilder.tasks]. A profile that does not declare it has
     * none, because a task is lost when its server ends.
     *
     * @since 2.3.0
     */
    public var isEnabled: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskSettings.after]; 10 seconds by default.
     *
     * @since 2.3.0
     */
    public var after: Duration = 10.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskSettings.timeToLive]; one hour by default.
     *
     * @since 2.3.0
     */
    public var timeToLive: Duration = 1.hours
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskSettings.pollInterval]; one second by default.
     *
     * @since 2.3.0
     */
    public var pollInterval: Duration = 1.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskSettings.maxTasks]; 1,000 by default.
     *
     * @since 2.3.0
     */
    public var maxTasks: Int = DEFAULT_TASKS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskSettings.maxTasksPerPrincipal]; 32 by default.
     *
     * @since 2.3.0
     */
    public var maxTasksPerPrincipal: Int = DEFAULT_TASKS_PER_PRINCIPAL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TaskSettings.clock]; the clock of the system by default.
     *
     * @since 2.3.0
     */
    public var clock: Clock = Clock.System
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): TaskSettings = TaskSettings(this)
}
