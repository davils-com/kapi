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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.call.Caller

/**
 * Decides what a caller sees. What a caller does not see is missing from every list and cannot be called; the caller
 * gets the same answer as for something that does not exist.
 *
 * It must decide at once and is called for every entry of every list; one that throws hides the entry.
 *
 * @since 2.3.0
 */
public fun interface Visibility {
    /**
     * Decides whether [caller] sees [offer].
     *
     * @param offer the tool, resource, template or prompt.
     * @param caller who asks.
     * @return whether the caller sees it.
     * @since 2.3.0
     */
    public fun isVisible(offer: Offer<*>, caller: Caller): Boolean

    /**
     * Holds the common rule.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Shows everything to everyone; the default.
         *
         * @since 2.3.0
         */
        public val ALL: Visibility = Visibility { _, _ -> true }
    }
}
