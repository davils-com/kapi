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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

/**
 * The tools of one API, in the order of its document, as the generator writes them with the artifact `Tools`.
 *
 * They contribute to a catalog with `operations`:
 *
 * ```kotlin
 * val pets = contribution("petstore") {
 *     operations(PetstoreTools.tools, client)
 * }
 * ```
 *
 * The tools are immutable and safe to share between threads.
 *
 * @property name the name of the API.
 * @property version the version of its document.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class OperationTools internal constructor(
    public val name: String,
    public val version: String,
    tools: List<OperationTool>,
) {
    /**
     * Every tool and resource.
     *
     * @since 2.3.0
     */
    public val all: List<OperationTool> = tools.immutableList()

    private val byName: Map<String, OperationTool> = all.associateBy(OperationTool::name)

    init {
        require(byName.size == all.size) { "Two tools of an API have different names" }
    }

    /**
     * Returns the tool called [name].
     *
     * @param name the name in the namespace, such as `getPet`.
     * @return the tool, or `null` when the API has none of that name.
     * @since 2.3.0
     */
    public operator fun get(name: String): OperationTool? = byName[name]

    override fun toString(): String =
        "OperationTools(${SafeText.text(name)}, ${SafeText.text(version)}, ${all.size} tools)"
}
