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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.server.operation.OperationRateLimit
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Declares [EndpointSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class EndpointSettingsBuilder internal constructor(
    working: CoroutineContext = Dispatchers.Default,
) : ValidatingBuilder<EndpointSettings>() {
    override val subject: String get() = "endpoint settings"

    internal val security: MutableList<List<SchemeUse>> = mutableListOf()

    internal var resource: ProtectedResource? = null
        private set

    internal var sessions: SessionLimits = SessionLimitsBuilder().build()
        private set

    /**
     * See [EndpointSettings.path]; `/mcp` by default.
     *
     * @since 2.3.0
     */
    public var path: String = "/mcp"
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.operation]; `mcp` by default. Several endpoints of one server need names of their own.
     *
     * @since 2.3.0
     */
    public var operation: String = "mcp"
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.origins]; empty by default. A server that is asked by web pages of other origins needs the
     * CORS plugin of Ktor besides.
     *
     * @since 2.3.0
     */
    public var origins: Set<String> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.hosts]; `null` by default. A host is named without its port.
     *
     * @since 2.3.0
     */
    public var hosts: Set<String>? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.rateLimit]; `null` by default.
     *
     * @since 2.3.0
     */
    public var rateLimit: OperationRateLimit? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.handshakes]; [HandshakeMode.Sessions] by default.
     *
     * @since 2.3.0
     */
    public var handshakes: HandshakeMode = HandshakeMode.Sessions
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.codecs]; [Codecs.Default] by default.
     *
     * @since 2.3.0
     */
    public var codecs: Codecs = Codecs.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.heartbeat]; `null` by default.
     *
     * @since 2.3.0
     */
    public var heartbeat: Duration? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.streamAfter]; 250 milliseconds by default.
     *
     * @since 2.3.0
     */
    public var streamAfter: Duration = 250.milliseconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [EndpointSettings.context]; [Dispatchers.Default] by default.
     *
     * @since 2.3.0
     */
    public var context: CoroutineContext = working
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Adds a way to be let in. A caller passes with any one of the alternatives and with everything it demands. The
     * authorizer of a scheme is set on the server; it must take only tokens whose audience is this endpoint.
     *
     * @param uses what the alternative demands together.
     * @since 2.3.0
     */
    public fun security(vararg uses: SchemeUse) {
        checkOpen()
        security += uses.toList()
    }

    /**
     * Declares the metadata for clients without a token.
     *
     * @param url the URL clients reach the endpoint at, such as `https://api.example.com/mcp`.
     * @param block who issues the tokens and for which scopes.
     * @since 2.3.0
     */
    public fun resource(url: String, block: ProtectedResourceBuilder.() -> Unit) {
        val declared = nested(
            builder = ProtectedResourceBuilder(url),
            property = EndpointSettings::resource,
            block = block,
        )
        declared?.let { found -> resource = found }
    }

    /**
     * Declares the limits of the sessions.
     *
     * @param block the limits.
     * @since 2.3.0
     */
    public fun sessions(block: SessionLimitsBuilder.() -> Unit) {
        val declared = nested(builder = SessionLimitsBuilder(), property = EndpointSettings::sessions, block = block)
        declared?.let { found -> sessions = found }
    }

    override fun assemble(): EndpointSettings = EndpointSettings(this)
}
