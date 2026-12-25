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

package com.davils.kapi.runtime.server.channel

import com.davils.kapi.runtime.server.request.Request
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration

/**
 * A typed WebSocket session of RFC 6455 of a channel of AsyncAPI 3: the messages a server receives and sends.
 *
 * Messages are read only when the handler asks for them, so a slow handler holds back the client through the flow
 * control of TCP; [send] suspends while the client reads slowly. The bounded queues of the `WebSockets` plugin lie
 * between them. A message that its codec cannot read or that breaks the rules of its schema closes the channel with
 * 1007 (Invalid Frame Payload Data), one that is too large with 1009 (Message Too Big). The session lives in the
 * coroutine of the connection, which Ktor owns,
 * and its handler is cancelled [ChannelLimits.handlerGrace] after the channel ended. It is safe to send from several
 * coroutines, also from the handler of another session; receive from one.
 *
 * @param Receive the type of the messages the server receives.
 * @param Send the type of the messages the server sends.
 * @since 1.0.0
 */
public interface ChannelSession<Receive : Any, Send : Any> {
    /**
     * The request that opened the channel, with the principal it was authorized as.
     *
     * @since 1.0.0
     */
    public val request: Request

    /**
     * The subprotocol both sides agreed on, or `null` for none.
     *
     * @since 1.0.0
     */
    public val protocol: String?

    /**
     * The messages as they arrive, until the client closes the channel.
     *
     * @since 1.0.0
     */
    public val incoming: Flow<Receive>

    /**
     * Receives the next message.
     *
     * @return the message, or `null` once the channel is closed.
     * @since 1.0.0
     */
    public suspend fun receive(): Receive?

    /**
     * Sends [message], suspending while the client does not take it.
     *
     * A client that takes nothing for [ChannelLimits.pingInterval] and [ChannelLimits.timeout] together loses its
     * channel. The end of the channel never cancels the caller: only the cancellation of the calling coroutine itself
     * is a [kotlin.coroutines.cancellation.CancellationException], so a handler that sends to the sessions of others
     * survives when one of them leaves.
     *
     * @param message the message.
     * @throws kotlinx.coroutines.channels.ClosedSendChannelException if the channel is closed, whoever closed it and
     * also when its client stopped answering.
     * @since 1.0.0
     */
    public suspend fun send(message: Send)

    /**
     * Sends [message] as a request and waits for the first message of the client with the same correlation id, by
     * the [ChannelEndpoint.correlation] of the endpoint.
     *
     * The session reads the messages of the client while it waits, so a request must not run at the same time as
     * [receive] or a collection of [incoming]. A message that is no reply is held, in order, for the next [receive];
     * once more than [ChannelLimits.maxHeldMessages] are held, the session closes the channel with 1008 (Policy
     * Violation) rather than buffer without bound. Messages that arrive after the timeout are read as any other, a late
     * reply too, and none is lost.
     *
     * @param message the request.
     * @param timeout how long to wait for the reply.
     * @return the reply, or why there is none.
     * @since 1.0.0
     */
    public suspend fun request(message: Send, timeout: Duration): ChannelReply<Receive>

    /**
     * Closes the channel with [code] and [reason] after every message [send] took; a client that takes nothing for
     * [ChannelLimits.pingInterval] and [ChannelLimits.timeout] together is cut off.
     *
     * @param code the close code of RFC 6455 §7.4; 1000 (Normal Closure) by default.
     * @param reason the reason, at most 123 bytes of UTF-8 without control characters.
     * @throws IllegalArgumentException if [reason] is too long or holds a control character.
     * @since 1.0.0
     */
    public suspend fun close(code: Short = NORMAL, reason: String = "")

    /**
     * The close codes of RFC 6455 §7.4.1 a server sends.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * 1000, Normal Closure.
         *
         * @since 1.0.0
         */
        public const val NORMAL: Short = 1000

        /**
         * 1001, Going Away.
         *
         * @since 1.0.0
         */
        public const val GOING_AWAY: Short = 1001

        /**
         * 1007, Invalid Frame Payload Data: a message its codec cannot read or that breaks the rules of its schema.
         *
         * @since 1.0.0
         */
        public const val INVALID_PAYLOAD: Short = 1007

        /**
         * 1008, Policy Violation.
         *
         * @since 1.0.0
         */
        public const val POLICY_VIOLATION: Short = 1008

        /**
         * 1009, Message Too Big.
         *
         * @since 1.0.0
         */
        public const val TOO_BIG: Short = 1009

        /**
         * 1011, Internal Error: the handler failed.
         *
         * @since 1.0.0
         */
        public const val INTERNAL_ERROR: Short = 1011
    }
}
