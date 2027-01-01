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
 * How grave a [LogEntry] is, from the least to the most, as RFC 5424 orders them.
 *
 * @since 2.3.0
 */
public enum class LogLevel {
    /**
     * For whoever looks for a mistake.
     *
     * @since 2.3.0
     */
    Debug,

    /**
     * What goes on.
     *
     * @since 2.3.0
     */
    Info,

    /**
     * Normal, but worth a look.
     *
     * @since 2.3.0
     */
    Notice,

    /**
     * Something may go wrong.
     *
     * @since 2.3.0
     */
    Warning,

    /**
     * Something went wrong.
     *
     * @since 2.3.0
     */
    Error,

    /**
     * A part does not work.
     *
     * @since 2.3.0
     */
    Critical,

    /**
     * Somebody must act now.
     *
     * @since 2.3.0
     */
    Alert,

    /**
     * Nothing works.
     *
     * @since 2.3.0
     */
    Emergency,
}
