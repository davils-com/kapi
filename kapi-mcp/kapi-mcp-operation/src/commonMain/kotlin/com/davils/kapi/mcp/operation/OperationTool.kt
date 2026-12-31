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
import com.davils.kapi.mcp.operation.internal.ArgumentBinding
import com.davils.kapi.mcp.operation.internal.BodyBinding
import com.davils.kapi.mcp.operation.internal.Definitions
import com.davils.kapi.mcp.operation.internal.SchemaText
import com.davils.kapi.runtime.client.call.Call
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * One operation of an API as a tool or a resource, as the generator describes it.
 *
 * It says what a model is told and how the arguments become the request; it holds no behavior. Its schemas are read
 * when they are first asked for.
 *
 * A tool is immutable and safe to share between threads.
 *
 * @since 2.3.0
 */
public class OperationTool internal constructor(builder: OperationToolBuilder, definitions: Definitions) {
    /**
     * The name of the tool in its namespace, such as `getPet`.
     *
     * @since 2.3.0
     */
    public val name: String = builder.name

    /**
     * The title a person reads, or `null`.
     *
     * @since 2.3.0
     */
    public val title: String? = builder.title

    /**
     * What the tool does, for the model that chooses it, or `null`.
     *
     * @since 2.3.0
     */
    public val description: String? = builder.description

    /**
     * What the document says about the effects of the operation.
     *
     * @since 2.3.0
     */
    public val hints: ToolHints = builder.hints

    /**
     * Whether the document demands an approval for every call, whatever the policy of the catalog.
     *
     * @since 2.3.0
     */
    public val isApprovalRequired: Boolean = builder.isApprovalRequired

    /**
     * The URI or the URI template the operation is read under when it is a resource, or `null` for a tool.
     *
     * @since 2.3.0
     */
    public val uri: String? = builder.uri

    /**
     * The media type of a resource, or `null` for a tool and for a resource whose answer has no content or several.
     *
     * @since 2.3.0
     */
    public val mediaType: String? = builder.mediaType

    internal val request: Call = builder.request
    internal val path: String = builder.path
    internal val arguments: List<ArgumentBinding> = builder.arguments.toList()
    internal val body: BodyBinding? = builder.body
    internal val fixed: Map<String, JsonElement> = builder.fixed.toMap()
    internal val isWrapped: Boolean = builder.isWrapped

    private val inputText: SchemaText = builder.inputText
    private val outputText: SchemaText? = builder.outputText

    /**
     * The `operationId` of the operation.
     *
     * @since 2.3.0
     */
    public val operation: String get() = request.operation

    /**
     * The JSON Schema of the arguments, which stands alone.
     *
     * @since 2.3.0
     */
    public val input: JsonObject by lazy { inputText.read(definitions.input) }

    /**
     * The JSON Schema of the structured result, which stands alone, or `null` when the operation answers without JSON.
     *
     * @since 2.3.0
     */
    public val output: JsonObject? by lazy { outputText?.read(definitions.output) }

    override fun toString(): String = "OperationTool($name, $hints)"
}
