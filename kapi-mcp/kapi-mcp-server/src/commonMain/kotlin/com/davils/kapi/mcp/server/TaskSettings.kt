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

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.positive
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * How calls of tools that take long go on as tasks.
 *
 * A client of the version 2026-07-28 that knows the extension `io.modelcontextprotocol/tasks` gets a task instead of a
 * result when a call takes longer than [after]. It asks for the result later, answers the questions of the tool there
 * and may cancel it. Other clients wait for their answer. A task lives in the memory of its server: it is gone when the
 * server ends, and several servers behind one address have to lead a client back to the same one. How long a tool may
 * run says the catalog, see [com.davils.kapi.mcp.core.catalog.CatalogLimits.callTimeout]. Immutable.
 *
 * @since 2.3.0
 */
public class TaskSettings internal constructor(builder: TaskSettingsBuilder) : Validatable {
    /**
     * Whether calls become tasks at all.
     *
     * @since 2.3.0
     */
    public val isEnabled: Boolean = builder.isEnabled

    /**
     * How long a call runs before it becomes a task; zero for one that does at once.
     *
     * @since 2.3.0
     */
    public val after: Duration = builder.after

    /**
     * How long the server keeps a task from its beginning, with its result. One that still runs then is cancelled.
     *
     * @since 2.3.0
     */
    public val timeToLive: Duration = builder.timeToLive

    /**
     * How long a client is asked to wait before it asks for a task again.
     *
     * @since 2.3.0
     */
    public val pollInterval: Duration = builder.pollInterval

    /**
     * The most tasks the server keeps. A call that finds no place is answered when it is done.
     *
     * @since 2.3.0
     */
    public val maxTasks: Int = builder.maxTasks

    /**
     * The most of them for one principal. Callers nobody authenticated only share [maxTasks].
     *
     * @since 2.3.0
     */
    public val maxTasksPerPrincipal: Int = builder.maxTasksPerPrincipal

    /**
     * Tells when a task began and changed.
     *
     * @since 2.3.0
     */
    public val clock: Clock = builder.clock

    override fun ValidationScope.validate() {
        nonNegative(::after, after)
        atMost(property = ::after, value = after, maximum = MAX_AFTER)
        positive(::timeToLive, timeToLive)
        atMost(property = ::timeToLive, value = timeToLive, maximum = MAX_TIME_TO_LIVE)
        positive(::pollInterval, pollInterval)
        atMost(property = ::pollInterval, value = pollInterval, maximum = MAX_AFTER)
        inRange(::maxTasks, maxTasks, 1..MAX_TASKS)
        inRange(::maxTasksPerPrincipal, maxTasksPerPrincipal, 1..MAX_TASKS)
    }

    /**
     * Shows the settings.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String = "TaskSettings(isEnabled=$isEnabled, after=$after, timeToLive=$timeToLive, " +
        "pollInterval=$pollInterval, maxTasks=$maxTasks, maxTasksPerPrincipal=$maxTasksPerPrincipal)"

    /**
     * Holds the ceilings of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The most tasks, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_TASKS: Int = 100_000

        /**
         * The longest [after] and [pollInterval].
         *
         * @since 2.3.0
         */
        public val MAX_AFTER: Duration = 1.hours

        /**
         * The longest [timeToLive].
         *
         * @since 2.3.0
         */
        public val MAX_TIME_TO_LIVE: Duration = 30.days
    }
}
