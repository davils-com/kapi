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
 * What is accepted from a server without a review, from the strictest to the loosest.
 *
 * @since 2.3.0
 */
public enum class PinTrust {
    /**
     * Nothing: everything is reviewed before its first use and after every change.
     *
     * @since 2.3.0
     */
    Nothing,

    /**
     * What the server offers the first time it is asked, because the application connected to it on purpose.
     * Everything it adds or changes later is reviewed.
     *
     * @since 2.3.0
     */
    FirstUse,

    /**
     * Everything new, whenever it comes. Only changes are reviewed, and everything new as well once a server has named
     * four times as many definitions of a kind as `ConnectionLimits.maxEntries` allows in one list.
     *
     * @since 2.3.0
     */
    Additions,

    /**
     * Everything. Nothing is kept, compared or reviewed.
     *
     * @since 2.3.0
     */
    Everything,
}
