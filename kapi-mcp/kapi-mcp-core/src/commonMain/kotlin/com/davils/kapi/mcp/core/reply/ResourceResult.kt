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

package com.davils.kapi.mcp.core.reply

import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

/**
 * What was read from a resource. Immutable.
 *
 * @param contents the contents, several for a resource that holds others, such as a directory.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ResourceResult(contents: List<ResourceContents>) : ResourceReply {
    /**
     * The contents, several for a resource that holds others.
     *
     * @since 2.3.0
     */
    public val contents: List<ResourceContents> = contents.immutableList()

    /**
     * Makes a result of one resource.
     *
     * @param contents the contents.
     * @since 2.3.0
     */
    public constructor(contents: ResourceContents) : this(listOf(contents))

    /**
     * Compares the contents.
     *
     * @param other the object to compare with.
     * @return whether [other] holds the same contents.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is ResourceResult && contents == other.contents

    /**
     * Returns the hash code of the contents.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = contents.hashCode()

    /**
     * Shows how many contents were read.
     *
     * @return the result as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ResourceResult(${contents.size} contents)"
}
