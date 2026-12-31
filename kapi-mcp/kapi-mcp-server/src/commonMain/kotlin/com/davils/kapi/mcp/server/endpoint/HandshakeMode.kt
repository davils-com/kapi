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

/**
 * What an endpoint does with clients of the versions before 2026-07-28, which begin with a handshake.
 *
 * @since 2.3.0
 */
public enum class HandshakeMode {
    /**
     * Keeps a session for each of them, as those versions intend it. The session lives in the process, so every
     * request of a client must reach the same instance.
     *
     * @since 2.3.0
     */
    Sessions,

    /**
     * Answers the handshake and keeps nothing, so any instance serves any request. A client then gets no message of
     * the server outside an answer, cannot cancel a call other than by leaving and cannot take up a broken answer.
     *
     * @since 2.3.0
     */
    Stateless,

    /**
     * Refuses them and names the version the endpoint speaks.
     *
     * @since 2.3.0
     */
    Refused,
}
