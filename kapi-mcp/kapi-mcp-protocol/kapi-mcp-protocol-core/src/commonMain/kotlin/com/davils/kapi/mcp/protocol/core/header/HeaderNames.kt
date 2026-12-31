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

package com.davils.kapi.mcp.protocol.core.header

import com.davils.kore.core.annotation.DavilsInternal

/**
 * The header fields of the Model Context Protocol over HTTP.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object HeaderNames {
    /**
     * The version of the protocol.
     *
     * @since 2.3.0
     */
    public const val VERSION: String = "MCP-Protocol-Version"

    /**
     * The method of the request.
     *
     * @since 2.3.0
     */
    public const val METHOD: String = "Mcp-Method"

    /**
     * What the request is about: the name of a tool or a prompt, or the URI of a resource.
     *
     * @since 2.3.0
     */
    public const val NAME: String = "Mcp-Name"

    /**
     * What precedes the name of a field that repeats an argument.
     *
     * @since 2.3.0
     */
    public const val PARAMETER_PREFIX: String = "Mcp-Param-"

    /**
     * The session of a version with a handshake.
     *
     * @since 2.3.0
     */
    public const val SESSION: String = "Mcp-Session-Id"

    /**
     * The last event a client received before its stream broke.
     *
     * @since 2.3.0
     */
    public const val LAST_EVENT: String = "Last-Event-ID"
}
