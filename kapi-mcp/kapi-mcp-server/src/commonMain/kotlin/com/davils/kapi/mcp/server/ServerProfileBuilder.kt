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

import com.davils.kapi.mcp.core.content.Icon
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration

private const val DEFAULT_PAGE_SIZE: Int = 100

/**
 * Declares a [ServerProfile]. Not thread-safe; the profile it builds is.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ServerProfileBuilder internal constructor(
    internal val name: String,
    internal val version: String,
) : ValidatingBuilder<ServerProfile>() {
    override val subject: String get() = "server profile"

    internal val icons: MutableList<Icon> = mutableListOf()

    internal var questions: QuestionSettings = QuestionSettingsBuilder().build()
        private set

    internal var subscriptions: SubscriptionSettings = SubscriptionSettingsBuilder().build()
        private set

    internal var tasks: TaskSettings = TaskSettingsBuilder().build()
        private set

    internal var logging: LoggingSettings = LoggingSettingsBuilder().build()
        private set

    /**
     * See [ServerProfile.title]; `null` by default.
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerProfile.instructions]; `null` by default.
     *
     * @since 2.3.0
     */
    public var instructions: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerProfile.hasContributedInstructions]; `true` by default. A model reads these instructions, so a server
     * that takes contributions of others may rather leave them out.
     *
     * @since 2.3.0
     */
    public var hasContributedInstructions: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerProfile.pageSize]; 100 by default.
     *
     * @since 2.3.0
     */
    public var pageSize: Int = DEFAULT_PAGE_SIZE
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerProfile.timeToLive]; zero by default, so that a client asks every time.
     *
     * @since 2.3.0
     */
    public var timeToLive: Duration = Duration.ZERO
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerProfile.isShared]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isShared: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Adds an icon.
     *
     * @param icon the icon.
     * @since 2.3.0
     */
    public fun icon(icon: Icon) {
        checkOpen()
        icons += icon
    }

    /**
     * Declares how the server asks the person at a client.
     *
     * @param block the settings.
     * @since 2.3.0
     */
    public fun questions(block: QuestionSettingsBuilder.() -> Unit) {
        val declared = nested(builder = QuestionSettingsBuilder(), property = ServerProfile::questions, block = block)
        declared?.let { found -> questions = found }
    }

    /**
     * Declares how the server tells its clients that something changed.
     *
     * @param block the settings.
     * @since 2.3.0
     */
    public fun subscriptions(block: SubscriptionSettingsBuilder.() -> Unit) {
        val declared = nested(
            builder = SubscriptionSettingsBuilder(),
            property = ServerProfile::subscriptions,
            block = block,
        )
        declared?.let { found -> subscriptions = found }
    }

    /**
     * Declares how calls that take long go on as tasks, and turns that on unless [block] says otherwise.
     *
     * @param block the settings.
     * @since 2.3.0
     */
    public fun tasks(block: TaskSettingsBuilder.() -> Unit = {}) {
        val declared = nested(builder = TaskSettingsBuilder(), property = ServerProfile::tasks) {
            isEnabled = true
            block()
        }
        declared?.let { found -> tasks = found }
    }

    /**
     * Declares how a client hears what a call says about itself, and turns that on unless [block] says otherwise.
     *
     * @param block the settings.
     * @since 2.3.0
     */
    public fun logging(block: LoggingSettingsBuilder.() -> Unit = {}) {
        val declared = nested(builder = LoggingSettingsBuilder(), property = ServerProfile::logging) {
            isEnabled = true
            block()
        }
        declared?.let { found -> logging = found }
    }

    override fun assemble(): ServerProfile = ServerProfile(this)
}
