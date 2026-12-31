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
 * Keeps logins, so that a person does not have to log in again after every start. What it keeps are secrets.
 *
 * @since 2.3.0
 */
public interface LoginStore {
    /**
     * Returns the login at a server.
     *
     * @param server the name the application gave the server.
     * @return the login, or `null` if there is none.
     * @since 2.3.0
     */
    public suspend fun load(server: String): SavedLogin?

    /**
     * Keeps the login at a server, in place of the one before. It is called again whenever the refresh token changed.
     *
     * @param server the name the application gave the server.
     * @param login the login.
     * @since 2.3.0
     */
    public suspend fun save(server: String, login: SavedLogin)

    /**
     * Forgets the login at a server.
     *
     * @param server the name the application gave the server.
     * @since 2.3.0
     */
    public suspend fun forget(server: String)
}
