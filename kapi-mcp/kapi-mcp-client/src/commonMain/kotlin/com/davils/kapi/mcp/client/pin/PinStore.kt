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

package com.davils.kapi.mcp.client.pin

/**
 * Keeps what was approved of every server, such as in a file, so that it outlives the application. Whoever can write
 * to it can approve anything.
 *
 * @since 2.3.0
 */
public interface PinStore {
    /**
     * Returns what was approved of a server.
     *
     * @param server the name the application gave the server.
     * @return what was approved, or `null` if the server is new.
     * @since 2.3.0
     */
    public suspend fun load(server: String): PinBook?

    /**
     * Keeps what was approved of a server, in place of everything kept for it before.
     *
     * @param server the name the application gave the server.
     * @param book what was approved.
     * @since 2.3.0
     */
    public suspend fun save(server: String, book: PinBook)
}
