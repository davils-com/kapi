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

package com.davils.kapi.mcp.core.tool

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares [ToolHints]. Not thread-safe; the hints it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ToolHintsBuilder internal constructor() : ValidatingBuilder<ToolHints>() {
    override val subject: String get() = "tool hints"

    /**
     * See [ToolHints.isReadOnly]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isReadOnly: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolHints.isDestructive]; `null`, the default, stands for a tool that is not read-only.
     *
     * @since 2.3.0
     */
    public var isDestructive: Boolean? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolHints.isIdempotent]; `null`, the default, stands for a read-only tool.
     *
     * @since 2.3.0
     */
    public var isIdempotent: Boolean? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolHints.isOpenWorld]; `true` by default.
     *
     * @since 2.3.0
     */
    public var isOpenWorld: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): ToolHints = ToolHints(this)
}
