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

package com.davils.kapi.mcp.client.login

/**
 * Chooses who vouches for a person or a program at a server. The server names the choices, so they are as trustworthy
 * as the server is.
 *
 * @since 2.3.0
 */
public fun interface IssuerChoice {
    /**
     * Chooses.
     *
     * @param issuers the authorization servers the server trusts, in its order.
     * @return one of them, or `null` for no login.
     * @since 2.3.0
     */
    public suspend fun choose(issuers: List<String>): String?
}
