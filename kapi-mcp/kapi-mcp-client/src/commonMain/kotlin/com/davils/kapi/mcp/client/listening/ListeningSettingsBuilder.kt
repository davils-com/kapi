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

package com.davils.kapi.mcp.client.listening

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val DEFAULT_RESOURCES: Int = 256

/**
 * Declares [ListeningSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ListeningSettingsBuilder internal constructor() : ValidatingBuilder<ListeningSettings>() {
    override val subject: String get() = "listening settings"

    /**
     * See [ListeningSettings.isEnabled]; `true` by default.
     *
     * @since 2.3.0
     */
    public var isEnabled: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ListeningSettings.maxResources]; 256 by default.
     *
     * @since 2.3.0
     */
    public var maxResources: Int = DEFAULT_RESOURCES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ListeningSettings.settle]; 100 milliseconds by default, at most [ListeningSettings.MAX_SETTLE].
     *
     * @since 2.3.0
     */
    public var settle: Duration = 100.milliseconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ListeningSettings.minPause]; 1 second by default.
     *
     * @since 2.3.0
     */
    public var minPause: Duration = 1.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ListeningSettings.maxPause]; 1 minute by default.
     *
     * @since 2.3.0
     */
    public var maxPause: Duration = 1.minutes
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ListeningSettings.maxAge]; 1 hour by default, at most [ListeningSettings.MAX_AGE].
     *
     * @since 2.3.0
     */
    public var maxAge: Duration = 1.hours
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): ListeningSettings = ListeningSettings(this)
}
