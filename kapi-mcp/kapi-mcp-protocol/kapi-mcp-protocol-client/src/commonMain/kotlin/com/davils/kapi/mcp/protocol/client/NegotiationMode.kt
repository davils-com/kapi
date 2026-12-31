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

package com.davils.kapi.mcp.protocol.client

import com.davils.kore.core.annotation.DavilsInternal

/**
 * Which versions of the protocol a client speaks.
 *
 * @since 2.3.0
 */
@DavilsInternal
public enum class NegotiationMode {
    /**
     * The version without a handshake first, and one with a handshake if the server does not know it.
     *
     * @since 2.3.0
     */
    Automatic,

    /**
     * Only the version without a handshake.
     *
     * @since 2.3.0
     */
    Stateless,

    /**
     * Only versions with a handshake.
     *
     * @since 2.3.0
     */
    Handshake,
}
