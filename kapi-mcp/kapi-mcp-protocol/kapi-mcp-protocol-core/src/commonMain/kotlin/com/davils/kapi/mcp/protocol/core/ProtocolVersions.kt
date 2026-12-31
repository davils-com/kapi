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

package com.davils.kapi.mcp.protocol.core

import com.davils.kore.core.annotation.DavilsInternal

/**
 * The versions of the Model Context Protocol kapi speaks.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ProtocolVersions {
    /**
     * The version without sessions: every request says which version it speaks and what its client can do.
     *
     * @since 2.3.0
     */
    public const val STATELESS: String = "2026-07-28"

    /**
     * The newest version that starts with a handshake.
     *
     * @since 2.3.0
     */
    public const val HANDSHAKE: String = "2025-11-25"

    /**
     * The version a message over HTTP speaks when nothing says so.
     *
     * @since 2.3.0
     */
    public const val UNNAMED: String = "2025-03-26"

    /**
     * Every version that starts with a handshake, the newest first.
     *
     * @since 2.3.0
     */
    public val handshakes: List<String> = listOf(HANDSHAKE, "2025-06-18", UNNAMED, "2024-11-05")

    /**
     * Every version, the newest first.
     *
     * @since 2.3.0
     */
    public val all: List<String> = listOf(STATELESS) + handshakes
}
