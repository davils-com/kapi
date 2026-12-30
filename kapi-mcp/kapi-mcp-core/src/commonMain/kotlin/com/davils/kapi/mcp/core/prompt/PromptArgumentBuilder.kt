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

package com.davils.kapi.mcp.core.prompt

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares a [PromptArgument]. Not thread-safe; the argument it builds is.
 *
 * @property name see [PromptArgument.name].
 * @since 2.3.0
 */
@DavilsDsl
public class PromptArgumentBuilder internal constructor(public val name: String) :
    ValidatingBuilder<PromptArgument>() {
    override val subject: String get() = "prompt argument"

    /**
     * See [PromptArgument.title].
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PromptArgument.description].
     *
     * @since 2.3.0
     */
    public var description: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PromptArgument.isRequired]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isRequired: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): PromptArgument = PromptArgument(this)
}
