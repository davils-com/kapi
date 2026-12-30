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

import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.serialization.json.JsonObject

/**
 * Declares a [ResourceTemplate]. Not thread-safe; the template it builds is.
 *
 * @property uriTemplate see [TemplateDefinition.uriTemplate].
 * @property name see [TemplateDefinition.name].
 * @since 2.3.0
 */
@DavilsDsl
public class TemplateBuilder internal constructor(public val uriTemplate: String, public val name: String) :
    ValidatingBuilder<ResourceTemplate>() {
    override val subject: String get() = "resource template"

    internal val icons: MutableList<Icon> = mutableListOf()

    internal var reader: (suspend (ResourceRequest) -> ResourceReply)? = null
        private set

    internal var completer: Completer? = null
        private set

    /**
     * See [TemplateDefinition.title].
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TemplateDefinition.description].
     *
     * @since 2.3.0
     */
    public var description: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TemplateDefinition.mediaType].
     *
     * @since 2.3.0
     */
    public var mediaType: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TemplateDefinition.annotations].
     *
     * @since 2.3.0
     */
    public var annotations: Annotations = Annotations.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [TemplateDefinition.metadata].
     *
     * @since 2.3.0
     */
    public var metadata: JsonObject = JsonSize.EMPTY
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
     * Sets what reads the resources of the template, within the time limit of the catalog and possibly from many
     * coroutines at once. What it throws never reaches the caller.
     *
     * @param reader reads a resource.
     * @since 2.3.0
     */
    public fun read(reader: suspend (ResourceRequest) -> ResourceReply) {
        checkOpen()
        this.reader = reader
    }

    /**
     * Sets what suggests values for the variables of the template.
     *
     * @param completer suggests values.
     * @since 2.3.0
     */
    public fun complete(completer: Completer) {
        checkOpen()
        this.completer = completer
    }

    override fun assemble(): ResourceTemplate = ResourceTemplate(this)
}
