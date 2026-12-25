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

package com.davils.kapi.runtime.client.call

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val HASH_FACTOR: Int = 31

private const val NONE: String = "none"

/**
 * The time a call may take: the whole call, the connection and the pause between two reads.
 *
 * A part that is `null` is left to the client, then to the engine: a call without a [request] ends when the engine
 * ends it, which CIO does after 15 seconds unless [connect] or [socket] is set. The time of the whole call does not
 * apply to a stream, neither that of kapi nor that of the engine: it may stay open as long as the server sends. The
 * time of a read does apply to it. Of a WebSocket channel the time of the whole call limits the handshake.
 *
 * The time of the whole call also covers the wait for the credentials of the call, of a stream and a channel too. A
 * user who signs in for an interactive grant of OAuth may take longer than that: the call then ends as timed out while
 * the sign-in goes on, so ask the token source for a token before the first call.
 *
 * @property request the time from `execute` to the end of the call: its credentials, its attempts and the pauses
 * between them, its second attempt after a 401 and its redirects included. The default retry makes no attempt whose
 * pause does not fit and ends the call with its last answer; another policy that waits past it ends as timed out.
 * @property connect the time to connect, handed to the engine.
 * @property socket the longest pause between two reads, which kapi measures itself, as some engines do not. The wait
 * for the head of the answer counts as one, with [connect] on top, for a call without a body; for a call with one and
 * for the pause between two writes it is up to the engine.
 * @since 1.0.0
 */
public class Timeout(
    public val request: Duration? = null,
    public val connect: Duration? = null,
    public val socket: Duration? = null,
) {
    internal val connectMillis: Long? get() = connect?.let(::wholeMillis)

    internal val socketMillis: Long? get() = socket?.let(::wholeMillis)

    internal val parts: List<Duration> get() = listOfNotNull(request, connect, socket)

    internal fun under(fallback: Timeout): Timeout = Timeout(
        request = request ?: fallback.request,
        connect = connect ?: fallback.connect,
        socket = socket ?: fallback.socket,
    )

    private fun wholeMillis(limit: Duration): Long {
        val millis = limit.inWholeMilliseconds
        return millis.takeIf { found -> found.milliseconds >= limit } ?: (millis + 1)
    }

    override fun equals(other: Any?): Boolean =
        other is Timeout && request == other.request && connect == other.connect && socket == other.socket

    override fun hashCode(): Int =
        (request.hashCode() * HASH_FACTOR + connect.hashCode()) * HASH_FACTOR + socket.hashCode()

    override fun toString(): String =
        "Timeout(request=${request ?: NONE}, connect=${connect ?: NONE}, socket=${socket ?: NONE})"
}
