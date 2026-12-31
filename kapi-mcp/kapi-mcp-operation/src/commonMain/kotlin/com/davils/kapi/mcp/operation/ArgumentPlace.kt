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

package com.davils.kapi.mcp.operation

/**
 * Where an argument of a tool goes in the request of its operation.
 *
 * @since 2.3.0
 */
public enum class ArgumentPlace {
    /**
     * A part of the path, such as `/pets/{petId}`.
     *
     * @since 2.3.0
     */
    Path,

    /**
     * A parameter of the query.
     *
     * @since 2.3.0
     */
    Query,

    /**
     * The whole query, as the JSON text of the argument.
     *
     * @since 2.3.0
     */
    QueryText,

    /**
     * A header field.
     *
     * @since 2.3.0
     */
    Header,

    /**
     * A cookie.
     *
     * @since 2.3.0
     */
    Cookie,
}
