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

package com.davils.kapi.mcp.client.question

import com.davils.kapi.mcp.core.content.Content
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * What the model of the application said to a server. Immutable.
 *
 * @property content the message of the model.
 * @property model the name of the model.
 * @property stopReason why the model stopped, such as `endTurn`, `stopSequence` or `maxTokens`, or `null`.
 * @since 2.3.0
 */
public class SamplingResult(
    public val content: Content,
    public val model: String,
    public val stopReason: String? = null,
) {
    override fun toString(): String = "SamplingResult(${SafeText.quoted(model)})"
}
