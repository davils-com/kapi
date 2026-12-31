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

package com.davils.kapi.mcp.client.event

/**
 * The steps of a login, in their order.
 *
 * @since 2.3.0
 */
public enum class LoginStep {
    /**
     * Asking the server which authorization servers it trusts.
     *
     * @since 2.3.0
     */
    Resource,

    /**
     * Choosing one of the authorization servers.
     *
     * @since 2.3.0
     */
    Issuer,

    /**
     * Asking the authorization server how it works.
     *
     * @since 2.3.0
     */
    Metadata,

    /**
     * Finding out how the application is known to the authorization server.
     *
     * @since 2.3.0
     */
    Client,

    /**
     * Getting a token, which may need a person.
     *
     * @since 2.3.0
     */
    Token,
}
