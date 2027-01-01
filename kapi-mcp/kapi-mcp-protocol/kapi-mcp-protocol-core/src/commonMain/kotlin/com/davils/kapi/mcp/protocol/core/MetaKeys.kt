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
 * The members of `_meta` that the Model Context Protocol defines.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object MetaKeys {
    /**
     * What every name that belongs to the protocol starts with.
     *
     * @since 2.3.0
     */
    public const val PREFIX: String = "io.modelcontextprotocol/"

    /**
     * The version of the protocol a request speaks.
     *
     * @since 2.3.0
     */
    public const val PROTOCOL_VERSION: String = "${PREFIX}protocolVersion"

    /**
     * What the client of a request can do.
     *
     * @since 2.3.0
     */
    public const val CLIENT_CAPABILITIES: String = "${PREFIX}clientCapabilities"

    /**
     * The name and version of the client.
     *
     * @since 2.3.0
     */
    public const val CLIENT_INFO: String = "${PREFIX}clientInfo"

    /**
     * The name and version of the server.
     *
     * @since 2.3.0
     */
    public const val SERVER_INFO: String = "${PREFIX}serverInfo"

    /**
     * The request a message of a subscription belongs to.
     *
     * @since 2.3.0
     */
    public const val SUBSCRIPTION_ID: String = "${PREFIX}subscriptionId"

    /**
     * The lowest level of what the server says about a request that the client wants to hear.
     *
     * @since 2.3.0
     */
    public const val LOG_LEVEL: String = "${PREFIX}logLevel"

    /**
     * What a client recognizes the progress of its request by.
     *
     * @since 2.3.0
     */
    public const val PROGRESS: String = "progressToken"

    /**
     * How many servers a call has passed through, so that a circle of servers ends.
     *
     * @since 2.3.0
     */
    public const val DEPTH: String = "com.davils.kapi/depth"
}
