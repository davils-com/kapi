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

package com.davils.kapi.mcp.protocol.core.message

import com.davils.kore.core.annotation.DavilsInternal

/**
 * The codes of the errors a message can answer with.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ErrorCodes {
    /**
     * The message is no JSON.
     *
     * @since 2.3.0
     */
    public const val PARSE: Int = -32_700

    /**
     * The JSON is no message.
     *
     * @since 2.3.0
     */
    public const val INVALID_REQUEST: Int = -32_600

    /**
     * Nobody serves the method.
     *
     * @since 2.3.0
     */
    public const val METHOD_NOT_FOUND: Int = -32_601

    /**
     * The parameters are not those of the method, or name what does not exist.
     *
     * @since 2.3.0
     */
    public const val INVALID_PARAMS: Int = -32_602

    /**
     * The request failed inside the server.
     *
     * @since 2.3.0
     */
    public const val INTERNAL: Int = -32_603

    /**
     * A header is missing, or says something else than the message.
     *
     * @since 2.3.0
     */
    public const val HEADER_MISMATCH: Int = -32_020

    /**
     * The client lacks something the request needs.
     *
     * @since 2.3.0
     */
    public const val MISSING_CAPABILITY: Int = -32_021

    /**
     * The server does not speak the version of the request.
     *
     * @since 2.3.0
     */
    public const val UNSUPPORTED_VERSION: Int = -32_022

    /**
     * The user has to visit an address first, in the version 2025-11-25.
     *
     * @since 2.3.0
     */
    public const val LINK_REQUIRED: Int = -32_042

    /**
     * The person at the client rejected what the server asked for.
     *
     * @since 2.3.0
     */
    public const val REJECTED: Int = -1
}
