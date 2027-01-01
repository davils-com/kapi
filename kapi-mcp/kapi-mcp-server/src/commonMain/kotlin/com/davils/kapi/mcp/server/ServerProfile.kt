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

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.maxLength
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.notBlank
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * How a server introduces itself to every client and how it deals with them, whichever way they are connected.
 * Immutable. Made with [serverProfile].
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ServerProfile internal constructor(builder: ServerProfileBuilder) : Validatable {
    /**
     * The name of the server, for programs.
     *
     * @since 2.3.0
     */
    public val name: String = builder.name

    /**
     * The version of the server.
     *
     * @since 2.3.0
     */
    public val version: String = builder.version

    /**
     * The name of the server for people, or `null`.
     *
     * @since 2.3.0
     */
    public val title: String? = builder.title

    /**
     * The icons of the server.
     *
     * @since 2.3.0
     */
    public val icons: List<Icon> = builder.icons.immutableList()

    /**
     * What a model should know to use the server, or `null`.
     *
     * @since 2.3.0
     */
    public val instructions: String? = builder.instructions

    /**
     * Whether the instructions of the contributions follow the ones of the server.
     *
     * @since 2.3.0
     */
    public val hasContributedInstructions: Boolean = builder.hasContributedInstructions

    /**
     * The most entries of a list that go into one answer.
     *
     * @since 2.3.0
     */
    public val pageSize: Int = builder.pageSize

    /**
     * How long a client may keep a list or a resource before it asks again.
     *
     * @since 2.3.0
     */
    public val timeToLive: Duration = builder.timeToLive

    /**
     * Whether every caller sees the same, so that whatever stands between client and server may share an answer.
     *
     * @since 2.3.0
     */
    public val isShared: Boolean = builder.isShared

    /**
     * How the server asks the person at a client.
     *
     * @since 2.3.0
     */
    public val questions: QuestionSettings = builder.questions

    /**
     * How the server tells its clients that something changed.
     *
     * @since 2.3.0
     */
    public val subscriptions: SubscriptionSettings = builder.subscriptions

    /**
     * How calls that take long go on as tasks.
     *
     * @since 2.3.0
     */
    public val tasks: TaskSettings = builder.tasks

    /**
     * How a client hears what a call says about itself.
     *
     * @since 2.3.0
     */
    public val logging: LoggingSettings = builder.logging

    override fun ValidationScope.validate() {
        notBlank(::name, name)
        maxLength(::name, name, ContributionLimits.MAX_TITLE_LENGTH)
        notBlank(::version, version)
        maxLength(::version, version, ContributionLimits.MAX_TITLE_LENGTH)
        title?.let { text -> maxLength(::title, text, ContributionLimits.MAX_TITLE_LENGTH) }
        instructions?.let { text -> maxLength(::instructions, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        atMost(property = ::icons, value = icons.size, maximum = ContributionLimits.MAX_ICONS)
        inRange(::pageSize, pageSize, 1..ContributionLimits.MAX_ENTRIES)
        nonNegative(::timeToLive, timeToLive)
        atMost(property = ::timeToLive, value = timeToLive, maximum = MAX_TIME_TO_LIVE)
    }

    /**
     * Shows the name and the version.
     *
     * @return the profile as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ServerProfile(${SafeText.quoted(name)}, ${SafeText.quoted(version)})"

    /**
     * Holds the ceilings of a profile.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The longest [timeToLive].
         *
         * @since 2.3.0
         */
        public val MAX_TIME_TO_LIVE: Duration = 365.days
    }
}
