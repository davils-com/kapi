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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult

private const val CONTEXT: String = "user_context"

private const val FIELD: String = "context"

private val cities: List<String> = listOf("paris", "park", "party")

internal fun ContributionBuilder.prompts() {
    prompt("test_simple_prompt") {
        description = "Says the same every time"
        render { PromptResult(listOf(PromptMessage.user("This is a simple prompt for testing."))) }
    }
    prompt("test_prompt_with_arguments") {
        description = "Says its arguments"
        listOf("arg1", "arg2").forEach { name ->
            argument(name) {
                description = "A test argument"
                isRequired = true
            }
        }
        render { request ->
            val values = request.arguments.entries.joinToString { [name, value] -> "$name='$value'" }
            PromptResult(listOf(PromptMessage.user("Prompt with arguments: $values")))
        }
        complete { request -> Completion(cities.filter { city -> city.startsWith(request.value) }) }
    }
    prompt("test_prompt_with_embedded_resource") {
        description = "Embeds a resource"
        argument("resourceUri") {
            description = "The address of the resource"
            isRequired = true
        }
        render { request ->
            val contents = ResourceContents.Text(
                uri = request.arguments.getValue("resourceUri"),
                text = "Embedded resource content for testing.",
                mediaType = "text/plain",
            )
            val text = PromptMessage.user("Please process the embedded resource above.")
            PromptResult(listOf(PromptMessage(Audience.User, Content.Embedded(contents)), text))
        }
    }
    prompt("test_prompt_with_image") {
        description = "Shows an image"
        render {
            val image = PromptMessage(Audience.User, Content.Image(pixel, PNG))
            PromptResult(listOf(image, PromptMessage.user("Please analyze the image above.")))
        }
    }
    prompt("test_input_required_result_prompt") {
        description = "Asks before it answers"
        render { request ->
            val question = askFor(key = CONTEXT, message = "What context should the prompt use?", field = FIELD)
            fieldIn(context = request.context, key = CONTEXT, field = FIELD)?.let { said ->
                PromptResult(listOf(PromptMessage.user("The context is $said")))
            } ?: InputRequired(listOf(question))
        }
    }
}
