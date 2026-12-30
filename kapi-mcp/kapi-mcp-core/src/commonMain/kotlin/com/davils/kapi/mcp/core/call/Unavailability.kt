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

package com.davils.kapi.mcp.core.call

/**
 * Why a call could not be served.
 *
 * @since 2.3.0
 */
public enum class Unavailability {
    /**
     * The contribution takes no new calls, because it is about to leave the catalog.
     *
     * @since 2.3.0
     */
    Draining,

    /**
     * The contribution left the catalog while the call ran.
     *
     * @since 2.3.0
     */
    Withdrawn,

    /**
     * As many calls run or wait for approval as the catalog allows.
     *
     * @since 2.3.0
     */
    Overloaded,

    /**
     * The audit could not record the call, so it did not run.
     *
     * @since 2.3.0
     */
    Unaudited,
}
