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

import com.davils.kapi.mcp.operation.internal.Definitions
import com.davils.kapi.mcp.operation.internal.PathPiece
import com.davils.kapi.runtime.client.call.Call
import com.davils.kore.core.annotation.DavilsDsl

/**
 * Collects the tools of one API, as generated code does.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class OperationToolsBuilder internal constructor() {
    private val drafts: MutableList<OperationToolBuilder> = mutableListOf()
    private var definitions: Definitions = Definitions.NONE

    /**
     * Sets the definitions the schemas of the tools share.
     *
     * @param content returns the JSON text in parts: an object with the members `input` and `output`, each an object of
     * schemas by their names. It is called once, when the first schema is read.
     * @since 2.3.0
     */
    public fun definitions(content: () -> List<String>) {
        definitions = Definitions(content)
    }

    /**
     * Adds a tool.
     *
     * @param name the name of the tool.
     * @param path the path of the operation, such as `/pets/{petId}`.
     * @param request what every request of the operation has in common, without a path.
     * @param configure describes the tool.
     * @throws IllegalArgumentException if the arguments in the path are not the ones [path] names.
     * @since 2.3.0
     */
    public fun tool(name: String, path: String, request: Call, configure: OperationToolBuilder.() -> Unit) {
        val draft = OperationToolBuilder(name, path, request)
        draft.configure()
        val placed = draft.arguments.filter { argument -> argument.place == ArgumentPlace.Path }
        val declared = placed.map { argument -> argument.format.name }
        val variables = PathPiece.of(path).filterIsInstance<PathPiece.Variable>()
        val named = variables.map(PathPiece.Variable::name)
        require(declared.toSet() == named.toSet()) {
            "The arguments in the path of the tool $name are not the ones $path names"
        }
        drafts += draft
    }

    internal fun build(name: String, version: String): OperationTools =
        OperationTools(name, version, drafts.map { draft -> OperationTool(draft, definitions) })
}
