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

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.operation.internal.Contributor
import com.davils.kapi.runtime.client.ApiClient

/**
 * Describes the tools of one API; generated code calls it.
 *
 * @param name the name of the API.
 * @param version the version of its document.
 * @param configure adds the tools.
 * @return the tools.
 * @throws IllegalArgumentException if two tools have one name.
 * @since 2.3.0
 */
public fun operationTools(name: String, version: String, configure: OperationToolsBuilder.() -> Unit): OperationTools {
    val builder = OperationToolsBuilder()
    builder.configure()
    return builder.build(name, version)
}

/**
 * Contributes the operations of [tools], which [client] calls with its own credentials.
 *
 * @param tools the tools of the API, such as `PetstoreTools.tools`.
 * @param client the client of the API.
 * @param configure selects the tools and sets what a failure shows.
 * @since 2.3.0
 */
public fun ContributionBuilder.operations(
    tools: OperationTools,
    client: ApiClient,
    configure: OperationsBuilder.() -> Unit = {},
) {
    operations(tools, OperationCaller(client::execute), configure)
}

/**
 * Contributes the operations of [tools], which [caller] carries out.
 *
 * An operation that is a resource becomes one, with a template when its URI has variables. Every other becomes a tool:
 * a successful answer in JSON is its structured result, any other text its content, and a failed answer an error the
 * model can read and act on.
 *
 * @param tools the tools of the API, such as `PetstoreTools.tools`.
 * @param caller carries out the operations.
 * @param configure selects the tools and sets what a failure shows.
 * @since 2.3.0
 */
public fun ContributionBuilder.operations(
    tools: OperationTools,
    caller: OperationCaller,
    configure: OperationsBuilder.() -> Unit = {},
) {
    val builder = OperationsBuilder()
    builder.configure()
    val contributor = Contributor(target = this, caller = caller, settings = builder)
    tools.all.filter(builder.selection).forEach(contributor::contribute)
}
