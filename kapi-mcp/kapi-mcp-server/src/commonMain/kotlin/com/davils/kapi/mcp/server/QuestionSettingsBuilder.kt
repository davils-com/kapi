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
import com.davils.krypt.primitive.key.SecretKey
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private const val DEFAULT_ROUNDS: Int = 8

/**
 * Declares [QuestionSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class QuestionSettingsBuilder internal constructor() : ValidatingBuilder<QuestionSettings>() {
    override val subject: String get() = "question settings"

    /**
     * See [QuestionSettings.keys]; empty by default. Several servers behind one address need the same keys, because any
     * of them may get the answer.
     *
     * @since 2.3.0
     */
    public var keys: List<SecretKey> = emptyList()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [QuestionSettings.timeout]; ten minutes by default.
     *
     * @since 2.3.0
     */
    public var timeout: Duration = 10.minutes
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [QuestionSettings.maxRounds]; 8 by default.
     *
     * @since 2.3.0
     */
    public var maxRounds: Int = DEFAULT_ROUNDS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [QuestionSettings.clock]; the clock of the system by default.
     *
     * @since 2.3.0
     */
    public var clock: Clock = Clock.System
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): QuestionSettings = QuestionSettings(this)
}
