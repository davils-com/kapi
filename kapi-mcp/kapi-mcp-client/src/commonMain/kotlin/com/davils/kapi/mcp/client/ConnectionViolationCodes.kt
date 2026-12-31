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

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes of the violations only connections have.
 *
 * @since 2.3.0
 */
public object ConnectionViolationCodes {
    /**
     * A server that is not reached over HTTP is connected to over HTTP.
     *
     * @since 2.3.0
     */
    public val ENDPOINT_UNSUPPORTED: ViolationCode = ViolationCode("kapi.mcp.endpoint-unsupported")

    /**
     * A setting that only works over HTTP is made for a line.
     *
     * @since 2.3.0
     */
    public val HTTP_ONLY: ViolationCode = ViolationCode("kapi.mcp.http-only")

    /**
     * A header field needs a secret, but there is nothing to ask for one.
     *
     * @since 2.3.0
     */
    public val SECRETS_MISSING: ViolationCode = ViolationCode("kapi.mcp.secrets-missing")

    /**
     * A header field that the connection sets itself is set by the description of the server.
     *
     * @since 2.3.0
     */
    public val HEADER_RESERVED: ViolationCode = ViolationCode("kapi.mcp.header-reserved")

    /**
     * A login does not say how to get a token.
     *
     * @since 2.3.0
     */
    public val GRANT_MISSING: ViolationCode = ViolationCode("kapi.mcp.grant-missing")
}
