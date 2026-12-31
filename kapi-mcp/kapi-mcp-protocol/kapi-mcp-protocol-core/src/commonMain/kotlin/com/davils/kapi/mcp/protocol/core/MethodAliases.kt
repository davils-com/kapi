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

package com.davils.kapi.mcp.protocol.core

import com.davils.kore.core.annotation.DavilsInternal

/**
 * Other names for the methods the official SDK keeps to older versions of the protocol, so that they pass through it
 * in the version without a handshake. An alias never reaches the other side.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object MethodAliases {
    private const val PREFIX: String = "com.davils.kapi/"

    private val hidden: Set<String> = setOf(MethodNames.GET_TASK, MethodNames.CANCEL_TASK)

    /**
     * Returns the name the SDK gets for a method.
     *
     * @param method the method.
     * @return its alias, or [method] if it needs none.
     * @since 2.3.0
     */
    public fun aliasOf(method: String): String = (PREFIX + method).takeIf { method in hidden } ?: method

    /**
     * Returns the method the SDK means.
     *
     * @param name the name the SDK has for it.
     * @return the method.
     * @since 2.3.0
     */
    public fun methodOf(name: String): String = name.removePrefix(PREFIX).takeIf(hidden::contains) ?: name
}
