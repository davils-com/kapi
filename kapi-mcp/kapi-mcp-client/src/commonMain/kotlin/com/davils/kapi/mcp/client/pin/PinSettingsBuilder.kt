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

package com.davils.kapi.mcp.client.pin

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares [PinSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class PinSettingsBuilder internal constructor() : ValidatingBuilder<PinSettings>() {
    override val subject: String get() = "pin settings"

    /**
     * See [PinSettings.trust]; [PinTrust.FirstUse] by default.
     *
     * @since 2.3.0
     */
    public var trust: PinTrust = PinTrust.FirstUse
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PinSettings.kinds]; [PinSettings.DEFAULT_KINDS] by default.
     *
     * @since 2.3.0
     */
    public var kinds: Set<DefinitionKind> = PinSettings.DEFAULT_KINDS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PinSettings.store]; a [MemoryPinStore] of the connection by default, which forgets everything when the
     * application ends.
     *
     * @since 2.3.0
     */
    public var store: PinStore = MemoryPinStore()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PinSettings.reviewer]; `null` by default, which blocks every change.
     *
     * @since 2.3.0
     */
    public var reviewer: DefinitionReviewer? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PinSettings.ignoredMembers]; empty by default. A server that writes something new into `_meta` every time
     * needs `_meta` here.
     *
     * @since 2.3.0
     */
    public var ignoredMembers: Set<String> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): PinSettings = PinSettings(this)
}
