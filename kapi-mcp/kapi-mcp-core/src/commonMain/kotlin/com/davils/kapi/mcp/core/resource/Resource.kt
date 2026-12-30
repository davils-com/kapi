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

package com.davils.kapi.mcp.core.resource

import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kapi.mcp.core.internal.READER_MESSAGE
import com.davils.kapi.mcp.core.internal.UNREADABLE
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlinx.coroutines.flow.Flow

/**
 * A resource with a fixed URI: what a client learns about it and the reader that serves it. Declared in a
 * [com.davils.kapi.mcp.core.ContributionBuilder]. Immutable and thread-safe.
 *
 * @since 2.3.0
 */
public class Resource internal constructor(builder: ResourceBuilder) : Validatable {
    /**
     * What a client learns about the resource.
     *
     * @since 2.3.0
     */
    public val definition: ResourceDefinition = ResourceDefinition(builder)

    /**
     * Emits whenever the contents changed, or `null` for a resource that does not tell. A server collects it only
     * while a client is subscribed to the resource.
     *
     * @since 2.3.0
     */
    public val updates: Flow<Unit>? = builder.updates

    private val declared: (suspend (ResourceRequest) -> ResourceReply)? = builder.reader

    internal val reader: suspend (ResourceRequest) -> ResourceReply = declared ?: UNREADABLE

    override fun ValidationScope.validate() {
        with(definition) { validate() }
        if (declared == null) fail(READER_MESSAGE, ContributionViolationCodes.MISSING_HANDLER)
    }

    /**
     * Shows the URI of the resource.
     *
     * @return the resource as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Resource($definition)"
}
