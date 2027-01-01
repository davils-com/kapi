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

import com.davils.kapi.mcp.client.internal.SettingsRules
import com.davils.kapi.mcp.client.listening.ListeningSettings
import com.davils.kapi.mcp.client.login.LoginSettings
import com.davils.kapi.mcp.client.pin.PinSettings
import com.davils.kapi.mcp.client.question.AnswerSettings
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.runtime.client.ClientSettingsBuilder
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * How a connection to a server elsewhere works. Immutable.
 *
 * @since 2.3.0
 */
public class ConnectionSettings internal constructor(builder: ConnectionSettingsBuilder) : Validatable {
    /**
     * The name the application gave the server, which names its pins, its login and its events.
     *
     * @since 2.3.0
     */
    public val name: String = builder.name

    internal val endpoint: RemoteEndpoint? = builder.endpoint

    internal val calls: ClientSettingsBuilder.() -> Unit = builder.calls

    /**
     * The name the application introduces itself with.
     *
     * @since 2.3.0
     */
    public val clientName: String = builder.clientName

    /**
     * The version the application introduces itself with.
     *
     * @since 2.3.0
     */
    public val clientVersion: String = builder.clientVersion

    /**
     * The name of the application for people, or `null`.
     *
     * @since 2.3.0
     */
    public val clientTitle: String? = builder.clientTitle

    /**
     * Which versions of the protocol the connection speaks.
     *
     * @since 2.3.0
     */
    public val mode: ConnectionMode = builder.mode

    /**
     * Whether to believe the server that a tool only reads or may be called twice. Such a tool needs no approval in a
     * catalog and is called again when its answer did not arrive.
     *
     * @since 2.3.0
     */
    public val isTrusted: Boolean = builder.isTrusted

    /**
     * How long the server may take for a question other than the call of a tool.
     *
     * @since 2.3.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * How long the server may take for the call of a tool.
     *
     * @since 2.3.0
     */
    public val callTimeout: Duration = builder.callTimeout

    /**
     * How long the server may take to say whether it needs a handshake, at most one minute.
     *
     * @since 2.3.0
     */
    public val probeTimeout: Duration = builder.probeTimeout

    /**
     * How long the server may take for the handshake, at most one minute.
     *
     * @since 2.3.0
     */
    public val openTimeout: Duration = builder.openTimeout

    /**
     * How long the server may take to take notice that the connection is closed, or that a question was given up.
     *
     * @since 2.3.0
     */
    public val closeTimeout: Duration = builder.closeTimeout

    /**
     * How much the connection takes and how often it tries.
     *
     * @since 2.3.0
     */
    public val limits: ConnectionLimits = builder.limits

    /**
     * How the server is held to what it said when it was approved.
     *
     * @since 2.3.0
     */
    public val pins: PinSettings = builder.pins

    /**
     * Who answers when the server needs something before it finishes a call.
     *
     * @since 2.3.0
     */
    public val answers: AnswerSettings = builder.answers

    /**
     * How the connection follows a call that the server goes on with as a task.
     *
     * @since 2.3.0
     */
    public val tasks: TaskTracking = builder.tasks

    /**
     * How the connection listens to what the server says by itself.
     *
     * @since 2.3.0
     */
    public val listening: ListeningSettings = builder.listening

    /**
     * The lowest level of what the server says about calls that [Connection.logs] tells, or `null` if the server is
     * not asked for anything.
     *
     * @since 2.3.0
     */
    public val logLevel: LogLevel? = builder.logLevel

    /**
     * How the connection logs in, or `null` if it does not.
     *
     * @since 2.3.0
     */
    public val login: LoginSettings? = builder.login

    /**
     * Where the secrets of header fields come from, or `null`.
     *
     * @since 2.3.0
     */
    public val secrets: SecretSource? = builder.secrets

    /**
     * The limits of the JSON the server sends.
     *
     * @since 2.3.0
     */
    public val codecs: Codecs = builder.codecs

    /**
     * Where the events go, or `null`.
     *
     * @since 2.3.0
     */
    public val events: EventBus? = builder.events

    /**
     * Which hosts the connection may call. It only counts over HTTP; those of a login are
     * [com.davils.kapi.mcp.client.login.LoginSettings.destinations].
     *
     * @since 2.3.0
     */
    public val destinations: DestinationPolicy = builder.destinations

    /**
     * What tells the connection how old an answer is.
     *
     * @since 2.3.0
     */
    public val timeSource: TimeSource.WithComparableMarks = builder.timeSource

    /**
     * Where the connection answers what the server asks for.
     *
     * @since 2.3.0
     */
    public val context: CoroutineContext = builder.context

    override fun ValidationScope.validate() {
        SettingsRules.check(scope = this, settings = this@ConnectionSettings)
    }

    @OptIn(DavilsInternal::class)
    override fun toString(): String = "ConnectionSettings(${SafeText.quoted(name)}, $mode, isTrusted=$isTrusted)"
}
