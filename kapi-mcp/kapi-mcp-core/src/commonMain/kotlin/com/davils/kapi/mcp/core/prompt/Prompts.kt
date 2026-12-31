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

/**
 * Declares a prompt on its own, to put it into a contribution later.
 *
 * @param name the name within its contribution.
 * @param block declares the prompt.
 * @return the prompt.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration is not valid.
 * @since 2.3.0
 */
public fun prompt(name: String, block: PromptBuilder.() -> Unit): Prompt {
    val builder = PromptBuilder(name)
    builder.block()
    return builder.build()
}
