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

package com.davils.kapi.mcp.protocol.core.request

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.immutableSet

/**
 * What a client wants to be told about. Immutable.
 *
 * @param lists the notifications about lists it wants, by their methods.
 * @param resources the URIs of the resources whose changes it wants to know.
 * @param tasks the ids of the tasks whose changes it wants to know.
 * @since 2.3.0
 */
@DavilsInternal
public class SubscriptionFilter(
    lists: Set<String>,
    resources: List<String>,
    tasks: List<String> = emptyList(),
) {
    /**
     * The notifications about lists it wants, by their methods.
     *
     * @since 2.3.0
     */
    public val lists: Set<String> = lists.immutableSet()

    /**
     * The URIs of the resources whose changes it wants to know, each once and in its order.
     *
     * @since 2.3.0
     */
    public val resources: List<String> = resources.distinct().immutableList()

    /**
     * The ids of the tasks whose changes it wants to know, each once and in its order.
     *
     * @since 2.3.0
     */
    public val tasks: List<String> = tasks.distinct().immutableList()

    private val fields: List<Any> get() = listOf(lists, resources, tasks)

    override fun equals(other: Any?): Boolean = other is SubscriptionFilter && fields == other.fields

    override fun hashCode(): Int = fields.hashCode()

    override fun toString(): String =
        "SubscriptionFilter(lists=$lists, resources=${resources.size}, tasks=${tasks.size})"
}
