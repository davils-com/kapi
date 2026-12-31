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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.core.request

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

/**
 * What a server asks a client. Immutable.
 *
 * @property method the method, such as `elicitation/create`.
 * @property params its parameters.
 * @since 2.3.0
 */
@DavilsInternal
public class InputQuestion(public val method: String, public val params: JsonObject) {
    override fun toString(): String = "InputQuestion(${SafeText.quoted(method)})"
}
