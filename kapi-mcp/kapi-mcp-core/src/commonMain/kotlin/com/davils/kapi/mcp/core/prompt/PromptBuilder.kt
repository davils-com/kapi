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

import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.serialization.json.JsonObject

/**
 * Declares a [Prompt]. Not thread-safe; the prompt it builds is.
 *
 * @property name see [PromptDefinition.name].
 * @since 2.3.0
 */
@DavilsDsl
public class PromptBuilder internal constructor(public val name: String) : ValidatingBuilder<Prompt>() {
    override val subject: String get() = "prompt"

    internal val arguments: MutableList<PromptArgument> = mutableListOf()

    internal val icons: MutableList<Icon> = mutableListOf()

    internal var renderer: (suspend (PromptRequest) -> PromptReply)? = null
        private set

    internal var completer: Completer? = null
        private set

    /**
     * See [PromptDefinition.title].
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PromptDefinition.description].
     *
     * @since 2.3.0
     */
    public var description: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [PromptDefinition.metadata].
     *
     * @since 2.3.0
     */
    public var metadata: JsonObject = JsonSize.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Declares an argument.
     *
     * @param name see [PromptArgument.name].
     * @param block the declaration.
     * @since 2.3.0
     */
    public fun argument(name: String, block: PromptArgumentBuilder.() -> Unit = {}) {
        collect(
            target = arguments,
            builder = PromptArgumentBuilder(name),
            property = PromptDefinition::arguments,
            block = block,
        )
    }

    /**
     * Adds an icon.
     *
     * @param icon the icon.
     * @since 2.3.0
     */
    public fun icon(icon: Icon) {
        checkOpen()
        icons += icon
    }

    /**
     * Sets what writes the messages, within the time limit of the catalog and possibly from many coroutines at once.
     * It gets declared arguments only and every required one. What it throws never reaches the caller.
     *
     * @param renderer writes the messages.
     * @since 2.3.0
     */
    public fun render(renderer: suspend (PromptRequest) -> PromptReply) {
        checkOpen()
        this.renderer = renderer
    }

    /**
     * Sets what suggests values for the arguments.
     *
     * @param completer suggests values.
     * @since 2.3.0
     */
    public fun complete(completer: Completer) {
        checkOpen()
        this.completer = completer
    }

    override fun assemble(): Prompt = Prompt(this)
}
