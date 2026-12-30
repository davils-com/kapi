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

package com.davils.kapi.mcp.core.prompt

import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * A prompt a person picks in a client: what the client learns about it and the renderer that writes its messages.
 * Declared in a [com.davils.kapi.mcp.core.ContributionBuilder]. Immutable and thread-safe.
 *
 * @since 2.3.0
 */
public class Prompt internal constructor(builder: PromptBuilder) : Validatable {
    /**
     * What a client learns about the prompt.
     *
     * @since 2.3.0
     */
    public val definition: PromptDefinition = PromptDefinition(builder)

    internal val completer: Completer? = builder.completer

    private val declared: (suspend (PromptRequest) -> PromptReply)? = builder.renderer

    internal val renderer: suspend (PromptRequest) -> PromptReply
        get() = checkNotNull(declared) { "A prompt has a renderer" }

    override fun ValidationScope.validate() {
        with(definition) { validate() }
        if (declared == null) {
            fail("needs a renderer, set with render { }", ContributionViolationCodes.MISSING_HANDLER)
        }
    }

    /**
     * Shows the name of the prompt.
     *
     * @return the prompt as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Prompt(${definition.name})"
}
