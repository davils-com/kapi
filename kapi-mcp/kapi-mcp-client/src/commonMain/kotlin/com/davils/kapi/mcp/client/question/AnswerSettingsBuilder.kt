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

package com.davils.kapi.mcp.client.question

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Declares [AnswerSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class AnswerSettingsBuilder internal constructor() : ValidatingBuilder<AnswerSettings>() {
    override val subject: String get() = "answer settings"

    /**
     * See [AnswerSettings.forms]; `null` by default.
     *
     * @since 2.3.0
     */
    public var forms: QuestionHandler? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.links]; `null` by default.
     *
     * @since 2.3.0
     */
    public var links: QuestionHandler? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.sampling]; `null` by default. The version 2026-07-28 advises servers against it.
     *
     * @since 2.3.0
     */
    public var sampling: SamplingHandler? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.roots]; `null` by default. The version 2026-07-28 advises servers against it.
     *
     * @since 2.3.0
     */
    public var roots: RootSource? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.isPassingOn]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isPassingOn: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.maxRounds]; 8 by default, at most [AnswerSettings.MAX_ROUNDS].
     *
     * @since 2.3.0
     */
    public var maxRounds: Int = 8
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.maxOpen]; 16 by default.
     *
     * @since 2.3.0
     */
    public var maxOpen: Int = 16
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AnswerSettings.timeout]; 5 minutes by default, at most [AnswerSettings.MAX_TIMEOUT]. An older server waits
     * inside the call, whose own time limit ends it then.
     *
     * @since 2.3.0
     */
    public var timeout: Duration = 5.minutes
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): AnswerSettings = AnswerSettings(this)
}
