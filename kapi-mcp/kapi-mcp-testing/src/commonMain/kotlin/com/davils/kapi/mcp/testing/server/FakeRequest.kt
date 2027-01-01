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

package com.davils.kapi.mcp.testing.server

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a connection sent to a [FakeServer]. Immutable.
 *
 * @property method the method, such as `tools/call`.
 * @property params the parameters as they came, with what the protocol adds below `_meta`.
 * @property id the id of the request, or `null` for a notification, which gets no answer.
 * @since 2.3.0
 */
public class FakeRequest internal constructor(
    public val method: String,
    public val params: JsonObject,
    public val id: JsonPrimitive?,
) {
    /**
     * Shows the method.
     *
     * @return the request as text, without its parameters.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "FakeRequest(${SafeText.text(method)}, id=${id ?: "none"})"
}
