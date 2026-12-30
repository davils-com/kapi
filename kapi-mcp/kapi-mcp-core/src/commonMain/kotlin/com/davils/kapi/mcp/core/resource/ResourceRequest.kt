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

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * One request to read a resource. Immutable and thread-safe.
 *
 * @property uri the URI that is read, which comes from the caller.
 * @property variables the values the URI gives the variables of a template, decoded and unchecked; empty for a
 * resource with a fixed URI. A value may hold any character, such as `/` or `..`, so a reader that builds a path from
 * it checks where that path leads.
 * @property context who reads and what came with the request.
 * @since 2.3.0
 */
public class ResourceRequest internal constructor(
    public val uri: String,
    public val variables: Map<String, String>,
    public val context: CallContext,
) {
    /**
     * Shows the URI and the caller.
     *
     * @return the request as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "ResourceRequest(${SafeText.quoted(uri)}, ${context.caller})"
}
