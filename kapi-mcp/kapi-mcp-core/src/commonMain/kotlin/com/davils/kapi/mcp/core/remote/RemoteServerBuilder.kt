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

package com.davils.kapi.mcp.core.remote

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares a [RemoteServer]. Not thread-safe; the server it builds is.
 *
 * @property name see [RemoteServer.name].
 * @since 2.3.0
 */
@DavilsDsl
public class RemoteServerBuilder internal constructor(public val name: String) : ValidatingBuilder<RemoteServer>() {
    override val subject: String get() = "remote server"

    /**
     * See [RemoteServer.title].
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [RemoteServer.description].
     *
     * @since 2.3.0
     */
    public var description: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [RemoteServer.endpoint]; must be set.
     *
     * @since 2.3.0
     */
    public var endpoint: RemoteEndpoint? = null
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): RemoteServer = RemoteServer(this)
}
