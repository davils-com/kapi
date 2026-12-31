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

/**
 * A line to a server that carries one JSON message after the other, such as the standard input and output of a program.
 * An application may bring its own.
 *
 * A connection opens a line, sends over it and closes it; after the server ended the line, or after it was closed, the
 * connection may open it again. A line that ends by itself frees everything behind it before it says so with
 * [LineReceiver.ended], because the connection does not close it then.
 *
 * @since 2.3.0
 */
public interface ServerLine {
    /**
     * Opens the line and returns as soon as messages may go both ways.
     *
     * @param receiver takes what the server sends, one message at a time and in order, until the line ends.
     * @return why the line cannot be opened, or `null` if it is open.
     * @since 2.3.0
     */
    public suspend fun open(receiver: LineReceiver): RemoteFailure?

    /**
     * Sends a message. It may be called from several coroutines at once, and messages must not mix. A call that is
     * cancelled leaves no part of its message on the line: the message goes out as a whole or not at all.
     *
     * @param message the message, one JSON object without a line break.
     * @return why the message was not sent, or `null` if it was.
     * @since 2.3.0
     */
    public suspend fun send(message: String): RemoteFailure?

    /**
     * Closes the line and frees everything behind it. Closing a line that is not open does nothing.
     *
     * @since 2.3.0
     */
    public suspend fun close()
}
