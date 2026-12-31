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

package com.davils.kapi.mcp.server.operation

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

private const val DEFAULT_ANSWER_BYTES: Int = 1_024 * 1_024

/**
 * Declares [LocalCallerSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class LocalCallerSettingsBuilder internal constructor() : ValidatingBuilder<LocalCallerSettings>() {
    override val subject: String get() = "local caller settings"

    internal val schemes: MutableMap<String, String> = mutableMapOf()

    /**
     * See [LocalCallerSettings.maxAnswerBytes]; 1 MiB by default.
     *
     * @since 2.3.0
     */
    public var maxAnswerBytes: Int = DEFAULT_ANSWER_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Lets callers of a tool pass a scheme of the operations with the credential they presented to the endpoint. The
     * authorizer of [via] is asked again, now for the scopes the operation demands. An operation with a scheme that is
     * not named here is refused.
     *
     * @param scheme the scheme of the operations.
     * @param via the scheme of the endpoint; the same name by default.
     * @since 2.3.0
     */
    public fun scheme(scheme: String, via: String = scheme) {
        checkOpen()
        schemes[scheme] = via
    }

    override fun assemble(): LocalCallerSettings = LocalCallerSettings(this)
}
