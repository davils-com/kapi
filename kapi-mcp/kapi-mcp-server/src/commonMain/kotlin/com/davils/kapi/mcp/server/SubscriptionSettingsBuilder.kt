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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

private const val DEFAULT_LISTENERS: Int = 1_000

private const val DEFAULT_LISTENERS_PER_PRINCIPAL: Int = 32

private const val DEFAULT_RESOURCES: Int = 100

/**
 * Declares [SubscriptionSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class SubscriptionSettingsBuilder internal constructor() : ValidatingBuilder<SubscriptionSettings>() {
    override val subject: String get() = "subscription settings"

    /**
     * See [SubscriptionSettings.isEnabled]; `true` by default.
     *
     * @since 2.3.0
     */
    public var isEnabled: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SubscriptionSettings.maxListeners]; 1,000 by default.
     *
     * @since 2.3.0
     */
    public var maxListeners: Int = DEFAULT_LISTENERS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SubscriptionSettings.maxListenersPerPrincipal]; 32 by default.
     *
     * @since 2.3.0
     */
    public var maxListenersPerPrincipal: Int = DEFAULT_LISTENERS_PER_PRINCIPAL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SubscriptionSettings.maxResources]; 100 by default.
     *
     * @since 2.3.0
     */
    public var maxResources: Int = DEFAULT_RESOURCES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SubscriptionSettings.interval]; 100 milliseconds by default.
     *
     * @since 2.3.0
     */
    public var interval: Duration = 100.milliseconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SubscriptionSettings.maxListening]; one hour by default.
     *
     * @since 2.3.0
     */
    public var maxListening: Duration = 1.hours
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): SubscriptionSettings = SubscriptionSettings(this)
}
