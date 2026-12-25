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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.server.channel

import com.davils.kapi.runtime.core.bounded
import com.davils.kapi.runtime.server.ServerViolationCodes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.time.Duration

/**
 * The limits of a WebSocket channel of RFC 6455.
 *
 * A message larger than [maxMessageBytes] closes the channel with the code 1009 (Message Too Big), whether it comes in
 * one frame or in many. Ktor counts the frames of a message together against its one limit for frames, so a session
 * reads frames up to the larger one of [maxFrameBytes] and [maxMessageBytes]. The server pings the client every
 * [pingInterval] and closes a channel whose client does not answer within [timeout]. It serves at most [maxSessions]
 * channels of an endpoint at once and cancels a handler [handlerGrace] after its channel ended. How many frames wait
 * in each direction is set by the `channels` of the `WebSockets` plugin, which must be bounded. Every limit has a hard
 * ceiling. The limits are immutable and safe to share between threads.
 *
 * @since 1.0.0
 */
public class ChannelLimits internal constructor(builder: ChannelLimitsBuilder) : Validatable {
    /**
     * The most bytes of one frame the `WebSockets` plugin of Ktor may be configured to read, at most
     * [HARD_FRAME_BYTES]: its `maxFrameSize` applies until the session has the limits of its channel, and a channel is
     * not mounted when it is larger.
     *
     * @since 1.0.0
     */
    public val maxFrameBytes: Int = builder.maxFrameBytes

    /**
     * The most bytes of one message, its frames together, at most [HARD_MESSAGE_BYTES].
     *
     * @since 1.0.0
     */
    public val maxMessageBytes: Int = builder.maxMessageBytes

    /**
     * The time between two pings of the server.
     *
     * @since 1.0.0
     */
    public val pingInterval: Duration = builder.pingInterval

    /**
     * How long the server waits for a pong or a close before it gives up on the client and cuts the connection.
     *
     * A send that the client does not take gives up after [pingInterval] and this time together. The frames of a
     * client wait in order behind those the handler has not received, its pongs too, so a handler that receives nothing
     * for that long while the queue of its channel is full loses its channel as well.
     *
     * @since 1.0.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * The most messages a session holds for a later receive while it waits for the reply to a request it sent, at
     * most [HARD_HELD_MESSAGES].
     *
     * @since 1.0.0
     */
    public val maxHeldMessages: Int = builder.maxHeldMessages

    /**
     * The most channels of the endpoint that are open at once in this process, at most [HARD_SESSIONS]; a handshake
     * over it is refused with `503 Service Unavailable` and the code
     * [com.davils.kapi.runtime.server.problem.ServerCodes.OVERLOADED].
     *
     * @since 2.1.0
     */
    public val maxSessions: Int = builder.maxSessions

    /**
     * How long a handler may go on after its channel ended, whoever closed it, before it is cancelled; zero cancels
     * it at once and [Duration.INFINITE] never.
     *
     * A handler that receives or sends learns of the end from the session; this ends one that waits for something
     * else, such as an event that never comes.
     *
     * @since 2.1.0
     */
    public val handlerGrace: Duration = builder.handlerGrace

    /**
     * Whether the channel may be mounted on a `WebSockets` plugin with extensions, such as `permessage-deflate`.
     *
     * An extension unpacks a message before [maxFrameBytes] and [maxMessageBytes] apply, so the application must limit
     * what it unpacks itself, such as by the `maxInflatedFrameSize` of `WebSocketDeflateExtension`, which is 256 MiB
     * unless it is set.
     *
     * @since 2.1.0
     */
    public val isExtensionAllowed: Boolean = builder.isExtensionAllowed

    override fun ValidationScope.validate() {
        bounded(::maxFrameBytes, HARD_FRAME_BYTES.toLong())
        bounded(::maxMessageBytes, HARD_MESSAGE_BYTES.toLong())
        bounded(::maxHeldMessages, HARD_HELD_MESSAGES.toLong())
        bounded(::maxSessions, HARD_SESSIONS.toLong())
        if (handlerGrace.isNegative()) {
            fail(::handlerGrace, "must not be negative", ServerViolationCodes.DURATION_INVALID)
        }
        if (!pingInterval.isPositive()) fail(::pingInterval, POSITIVE, ServerViolationCodes.DURATION_INVALID)
        if (!timeout.isPositive()) fail(::timeout, POSITIVE, ServerViolationCodes.DURATION_INVALID)
    }

    override fun toString(): String = "ChannelLimits(frameBytes=$maxFrameBytes, messageBytes=$maxMessageBytes, " +
        "pingInterval=$pingInterval, timeout=$timeout, heldMessages=$maxHeldMessages, sessions=$maxSessions, " +
        "handlerGrace=$handlerGrace, extensionAllowed=$isExtensionAllowed)"

    /**
     * The default limits and the hard ceilings.
     *
     * @since 1.0.0
     */
    public companion object {
        private const val POSITIVE: String = "must be positive"

        /**
         * The hard ceiling of [maxFrameBytes], 16 MiB.
         *
         * @since 1.0.0
         */
        public const val HARD_FRAME_BYTES: Int = 16 * 1_024 * 1_024

        /**
         * The hard ceiling of [maxMessageBytes], 64 MiB.
         *
         * @since 1.0.0
         */
        public const val HARD_MESSAGE_BYTES: Int = 64 * 1_024 * 1_024

        /**
         * The hard ceiling of [maxHeldMessages], 4096.
         *
         * @since 1.0.0
         */
        public const val HARD_HELD_MESSAGES: Int = 4_096

        /**
         * The hard ceiling of [maxSessions].
         *
         * @since 2.1.0
         */
        public const val HARD_SESSIONS: Int = 1_000_000

        /**
         * The default limits: 64 KiB per frame, 1 MiB per message, a ping every 30 seconds, a timeout of 15, 64 held
         * messages, 4,096 channels at once, 15 seconds for a handler whose channel ended and no extensions.
         *
         * @since 1.0.0
         */
        public val Default: ChannelLimits = ChannelLimitsBuilder().build()
    }
}
