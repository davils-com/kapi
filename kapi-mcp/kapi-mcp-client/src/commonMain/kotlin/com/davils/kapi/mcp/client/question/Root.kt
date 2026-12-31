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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.client.question

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * A folder an application works in. It tells a server where to look and keeps it from nothing. Immutable.
 *
 * @property uri the address of the folder, which begins with `file://`.
 * @property name its name for people, or `null`.
 * @throws IllegalArgumentException if [uri] is none of a file.
 * @since 2.3.0
 */
public class Root(public val uri: String, public val name: String? = null) {
    init {
        require(uri.startsWith("file://")) { "The address of a root begins with file://" }
    }

    override fun equals(other: Any?): Boolean = other is Root && uri == other.uri && name == other.name

    override fun hashCode(): Int = listOf(uri, name).hashCode()

    override fun toString(): String = "Root(${SafeText.quoted(uri)})"
}
