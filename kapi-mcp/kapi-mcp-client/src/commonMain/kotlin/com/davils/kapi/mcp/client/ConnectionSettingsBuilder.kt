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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.listening.ListeningSettings
import com.davils.kapi.mcp.client.listening.ListeningSettingsBuilder
import com.davils.kapi.mcp.client.login.LoginSettings
import com.davils.kapi.mcp.client.login.LoginSettingsBuilder
import com.davils.kapi.mcp.client.pin.PinSettings
import com.davils.kapi.mcp.client.pin.PinSettingsBuilder
import com.davils.kapi.mcp.client.question.AnswerSettings
import com.davils.kapi.mcp.client.question.AnswerSettingsBuilder
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.runtime.client.ClientSettingsBuilder
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Declares [ConnectionSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ConnectionSettingsBuilder internal constructor(
    internal val name: String,
    internal val endpoint: RemoteEndpoint?,
) : ValidatingBuilder<ConnectionSettings>() {
    override val subject: String get() = "connection settings"

    internal var calls: ClientSettingsBuilder.() -> Unit = {}
        private set

    internal var limits: ConnectionLimits = ConnectionLimitsBuilder().build()
        private set

    internal var pins: PinSettings = PinSettingsBuilder().build()
        private set

    internal var answers: AnswerSettings = AnswerSettingsBuilder().build()
        private set

    internal var tasks: TaskTracking = TaskTrackingBuilder().build()
        private set

    internal var listening: ListeningSettings = ListeningSettingsBuilder().build()
        private set

    internal var login: LoginSettings? = null
        private set

    /**
     * See [ConnectionSettings.clientName]; `kapi` by default.
     *
     * @since 2.3.0
     */
    public var clientName: String = "kapi"
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.clientVersion]; `unknown` by default.
     *
     * @since 2.3.0
     */
    public var clientVersion: String = "unknown"
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.clientTitle]; `null` by default.
     *
     * @since 2.3.0
     */
    public var clientTitle: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.mode]; [ConnectionMode.Automatic] by default.
     *
     * @since 2.3.0
     */
    public var mode: ConnectionMode = ConnectionMode.Automatic
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.isTrusted]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isTrusted: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.logLevel]; `null` by default.
     *
     * @since 2.3.0
     */
    public var logLevel: LogLevel? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.timeout]; 30 seconds by default.
     *
     * @since 2.3.0
     */
    public var timeout: Duration = 30.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.callTimeout]; five minutes by default.
     *
     * @since 2.3.0
     */
    public var callTimeout: Duration = 5.minutes
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.probeTimeout]; ten seconds by default.
     *
     * @since 2.3.0
     */
    public var probeTimeout: Duration = 10.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.openTimeout]; 30 seconds by default.
     *
     * @since 2.3.0
     */
    public var openTimeout: Duration = 30.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.closeTimeout]; five seconds by default.
     *
     * @since 2.3.0
     */
    public var closeTimeout: Duration = 5.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.secrets]; `null` by default.
     *
     * @since 2.3.0
     */
    public var secrets: SecretSource? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.codecs]; [Codecs.Default] by default.
     *
     * @since 2.3.0
     */
    public var codecs: Codecs = Codecs.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.events]; `null` by default.
     *
     * @since 2.3.0
     */
    public var events: EventBus? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.destinations]; [DestinationPolicy.Default] by default, which allows `https` to public
     * hosts. A server on the machine or in the own network needs a policy that names it:
     * ```
     * destinations = destinationPolicy {
     *     schemes = setOf("http")
     *     hosts = setOf("127.0.0.1")
     * }
     * ```
     *
     * @since 2.3.0
     */
    public var destinations: DestinationPolicy = DestinationPolicy.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.timeSource]; [TimeSource.Monotonic] by default.
     *
     * @since 2.3.0
     */
    public var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ConnectionSettings.context]; empty by default, which is where the message of the server was read.
     *
     * @since 2.3.0
     */
    public var context: CoroutineContext = EmptyCoroutineContext
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Declares how the requests over HTTP are sent: where they may go, how they are measured and traced, how the
     * connection protects itself from a server that fails. The address and the credentials come from the connection.
     *
     * @param configure declares the settings of the requests.
     * @since 2.3.0
     */
    public fun calls(configure: ClientSettingsBuilder.() -> Unit) {
        checkOpen()
        calls = configure
    }

    /**
     * Declares the limits.
     *
     * @param configure declares them.
     * @since 2.3.0
     */
    public fun limits(configure: ConnectionLimitsBuilder.() -> Unit) {
        checkOpen()
        val builder = ConnectionLimitsBuilder()
        builder.configure()
        limits = builder.build()
    }

    /**
     * Declares how the server is held to what it said when it was approved.
     *
     * @param configure declares it.
     * @since 2.3.0
     */
    public fun pins(configure: PinSettingsBuilder.() -> Unit) {
        checkOpen()
        val builder = PinSettingsBuilder()
        builder.configure()
        pins = builder.build()
    }

    /**
     * Declares who answers when the server needs something before it finishes a call. Without it the server learns that
     * nobody does.
     *
     * @param configure declares it.
     * @since 2.3.0
     */
    public fun answers(configure: AnswerSettingsBuilder.() -> Unit) {
        checkOpen()
        val builder = AnswerSettingsBuilder()
        builder.configure()
        answers = builder.build()
    }

    /**
     * Declares how the connection follows a call that the server goes on with as a task.
     *
     * @param configure declares it.
     * @since 2.3.0
     */
    public fun tasks(configure: TaskTrackingBuilder.() -> Unit) {
        checkOpen()
        val builder = TaskTrackingBuilder()
        builder.configure()
        tasks = builder.build()
    }

    /**
     * Declares how the connection listens to what the server says by itself.
     *
     * @param configure declares it.
     * @since 2.3.0
     */
    public fun listening(configure: ListeningSettingsBuilder.() -> Unit) {
        checkOpen()
        val builder = ListeningSettingsBuilder()
        builder.configure()
        listening = builder.build()
    }

    /**
     * Declares how the connection logs in when the server asks for it. Only over HTTP.
     *
     * @param configure declares it.
     * @since 2.3.0
     */
    public fun login(configure: LoginSettingsBuilder.() -> Unit) {
        checkOpen()
        val builder = LoginSettingsBuilder()
        builder.configure()
        login = builder.build()
    }

    override fun assemble(): ConnectionSettings = ConnectionSettings(this)
}
