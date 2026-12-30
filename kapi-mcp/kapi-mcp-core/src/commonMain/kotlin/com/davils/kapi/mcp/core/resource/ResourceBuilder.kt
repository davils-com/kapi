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

import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * Declares a [Resource]. Not thread-safe; the resource it builds is.
 *
 * @property uri see [ResourceDefinition.uri].
 * @property name see [ResourceDefinition.name].
 * @since 2.3.0
 */
@DavilsDsl
public class ResourceBuilder internal constructor(public val uri: String, public val name: String) :
    ValidatingBuilder<Resource>() {
    override val subject: String get() = "resource"

    internal val icons: MutableList<Icon> = mutableListOf()

    internal var reader: (suspend (ResourceRequest) -> ResourceReply)? = null
        private set

    /**
     * See [ResourceDefinition.title].
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ResourceDefinition.description].
     *
     * @since 2.3.0
     */
    public var description: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ResourceDefinition.mediaType].
     *
     * @since 2.3.0
     */
    public var mediaType: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ResourceDefinition.size].
     *
     * @since 2.3.0
     */
    public var size: Long? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ResourceDefinition.annotations].
     *
     * @since 2.3.0
     */
    public var annotations: Annotations = Annotations.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ResourceDefinition.metadata].
     *
     * @since 2.3.0
     */
    public var metadata: JsonObject = JsonSize.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [Resource.updates].
     *
     * @since 2.3.0
     */
    public var updates: Flow<Unit>? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Adds an icon.
     *
     * @param icon the icon.
     * @since 2.3.0
     */
    public fun icon(icon: Icon) {
        checkOpen()
        icons += icon
    }

    /**
     * Sets what reads the resource, within the time limit of the catalog and possibly from many coroutines at once.
     * What it throws never reaches the caller.
     *
     * @param reader reads the resource.
     * @since 2.3.0
     */
    public fun read(reader: suspend (ResourceRequest) -> ResourceReply) {
        checkOpen()
        this.reader = reader
    }

    override fun assemble(): Resource = Resource(this)
}
