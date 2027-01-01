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

package com.davils.kapi.mcp.client.question

import com.davils.kapi.mcp.core.reply.Root

/**
 * Tells a server which folders the application works in.
 *
 * @since 2.3.0
 */
public fun interface RootSource {
    /**
     * Returns the folders. It is asked every time a server wants to know, so that they may change.
     *
     * @return the folders this server may know of.
     * @since 2.3.0
     */
    public suspend fun roots(): List<Root>
}
