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

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.positive
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * How a connection follows a call that the server goes on with as a task, by the extension
 * `io.modelcontextprotocol/tasks` of the version 2026-07-28. Whoever calls notices nothing of it: the connection asks
 * for the task until it has a result and cancels it when nobody waits for it any more. Immutable.
 *
 * @since 2.3.0
 */
public class TaskTracking internal constructor(builder: TaskTrackingBuilder) : Validatable {
    /**
     * Whether a server may go on with a call as a task.
     *
     * @since 2.3.0
     */
    public val isEnabled: Boolean = builder.isEnabled

    /**
     * How long a task may take, with the time people need for its questions.
     *
     * @since 2.3.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * How long to wait between two questions for a task whose server does not say it.
     *
     * @since 2.3.0
     */
    public val pollInterval: Duration = builder.pollInterval

    /**
     * The shortest time between two questions, whatever the server says.
     *
     * @since 2.3.0
     */
    public val minPollInterval: Duration = builder.minPollInterval

    /**
     * The longest time between two questions, whatever the server says.
     *
     * @since 2.3.0
     */
    public val maxPollInterval: Duration = builder.maxPollInterval

    override fun ValidationScope.validate() {
        positive(::timeout, timeout)
        atMost(property = ::timeout, value = timeout, maximum = MAX_TIMEOUT)
        positive(::pollInterval, pollInterval)
        positive(::minPollInterval, minPollInterval)
        if (maxPollInterval < minPollInterval) {
            fail(::maxPollInterval, "must be at least the shortest", ViolationCode.OUT_OF_RANGE)
        }
    }

    override fun toString(): String = "TaskTracking(isEnabled=$isEnabled, timeout=$timeout)"

    /**
     * Holds the ceilings of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The longest [timeout].
         *
         * @since 2.3.0
         */
        public val MAX_TIMEOUT: Duration = 30.days
    }
}
