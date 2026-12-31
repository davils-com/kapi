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

import com.davils.kapi.mcp.core.tool.ToolHints
import com.davils.kapi.mcp.core.tool.ToolHintsBuilder
import com.davils.kapi.mcp.core.tool.toolHints
import com.davils.kapi.mcp.operation.internal.ArgumentBinding
import com.davils.kapi.mcp.operation.internal.BodyBinding
import com.davils.kapi.mcp.operation.internal.SchemaText
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kore.core.annotation.DavilsDsl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Describes one [OperationTool], as generated code does.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class OperationToolBuilder internal constructor(
    internal val name: String,
    internal val path: String,
    internal val request: Call,
) {
    internal var hints: ToolHints = toolHints { }
        private set
    internal val arguments: MutableList<ArgumentBinding> = mutableListOf()
    internal val fixed: MutableMap<String, JsonElement> = mutableMapOf()
    internal var body: BodyBinding? = null
        private set
    internal var inputText: SchemaText = SchemaText.NO_ARGUMENTS
        private set
    internal var outputText: SchemaText? = null
        private set

    /**
     * The title a person reads.
     *
     * @since 2.3.0
     */
    public var title: String? = null

    /**
     * What the tool does, for the model that chooses it.
     *
     * @since 2.3.0
     */
    public var description: String? = null

    /**
     * Whether every call needs an approval.
     *
     * @since 2.3.0
     */
    public var isApprovalRequired: Boolean = false

    /**
     * The URI or the URI template of a resource; `null` makes a tool.
     *
     * @since 2.3.0
     */
    public var uri: String? = null

    /**
     * The media type of a resource as the document describes it; a tool has none.
     *
     * @since 2.3.0
     */
    public var mediaType: String? = null

    /**
     * Whether the structured result holds the answer as its member `result`, because the answer is no object.
     *
     * @since 2.3.0
     */
    public var isWrapped: Boolean = false

    /**
     * Sets what the document says about the effects of the operation.
     *
     * @param block the hints.
     * @throws com.davils.kore.core.validation.report.ValidationException if the hints contradict each other.
     * @since 2.3.0
     */
    public fun hints(block: ToolHintsBuilder.() -> Unit) {
        hints = toolHints(block)
    }

    /**
     * Sends the argument [name] as a parameter.
     *
     * @param name the name of the argument.
     * @param place where the parameter goes.
     * @param format the name and the style of the parameter in the request.
     * @since 2.3.0
     */
    public fun argument(name: String, place: ArgumentPlace, format: ParameterFormat) {
        arguments += ArgumentBinding(name, place, format)
    }

    /**
     * Sends [value] for the argument [name], which the tool does not show.
     *
     * @param name the name of the argument.
     * @param value the JSON text of the value.
     * @throws kotlinx.serialization.SerializationException if [value] is no JSON.
     * @since 2.3.0
     */
    public fun fixed(name: String, value: String) {
        fixed[name] = Json.parseToJsonElement(value)
    }

    /**
     * Sends the argument [name] as JSON content.
     *
     * @param name the name of the argument.
     * @param mediaType the media type of the content.
     * @since 2.3.0
     */
    public fun jsonBody(name: String, mediaType: MediaType) {
        body = BodyBinding.Json(name, mediaType)
    }

    /**
     * Sends the members of the argument [name], an object, as the fields of a form.
     *
     * @param name the name of the argument.
     * @param jsonFields the fields that are sent as JSON text.
     * @since 2.3.0
     */
    public fun formBody(name: String, jsonFields: List<String> = emptyList()) {
        body = BodyBinding.Form(name, jsonFields.toSet())
    }

    /**
     * Sets the schema of the arguments.
     *
     * @param parts the JSON text of the schema, in parts.
     * @param definitions the names of the definitions the schema leads to.
     * @since 2.3.0
     */
    public fun input(parts: List<String>, definitions: List<String> = emptyList()) {
        inputText = SchemaText(parts, definitions)
    }

    /**
     * Sets the schema of the structured result.
     *
     * @param parts the JSON text of the schema, in parts.
     * @param definitions the names of the definitions the schema leads to.
     * @since 2.3.0
     */
    public fun output(parts: List<String>, definitions: List<String> = emptyList()) {
        outputText = SchemaText(parts, definitions)
    }
}
