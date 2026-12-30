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

package com.davils.kapi.mcp.core.catalog

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.orderedCopy
import com.davils.kore.core.text.SafeText

/**
 * A request for suggestions, as a client sends it. Immutable.
 *
 * @property target what is being filled in.
 * @property argument the name of the argument or the variable.
 * @property value what was typed so far.
 * @param resolved the values of the other arguments that are known already.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class CompletionQuery(
    public val target: CompletionTarget,
    public val argument: String,
    public val value: String,
    resolved: Map<String, String> = emptyMap(),
) {
    /**
     * The values of the other arguments that are known already.
     *
     * @since 2.3.0
     */
    public val resolved: Map<String, String> = resolved.orderedCopy()

    /**
     * Shows the target and the argument, never a value.
     *
     * @return the query as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CompletionQuery($target, ${SafeText.quoted(argument)})"
}
