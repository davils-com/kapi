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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.tool.plan.ToolAnswer
import com.davils.kapi.codegen.core.tool.plan.ToolSchema
import com.davils.kapi.spec.openapi.export.SchemaUse
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.content.Response
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

private const val JSON: String = "application/json"
private const val TEXT: String = "text/"
private const val SUCCESS: Char = '2'
private const val OTHERS: String = "default"
private val streams: Set<String> = setOf(
    "text/event-stream",
    "application/x-ndjson",
    "application/jsonl",
    "application/x-jsonlines",
    "application/json-seq",
)

@OptIn(DavilsInternal::class)
internal class ToolAnswers(
    private val scope: PlanScope,
    private val schemas: ToolSchemas,
    private val shapes: ArgumentShapes,
) {
    fun of(site: ToolSite, problems: ToolProblems): ToolAnswer {
        val responses = responsesOf(site)
        val named = responses.filterKeys { status -> status.first() == SUCCESS }
        val successes = named.ifEmpty { responses.filterKeys { status -> status == OTHERS } }
        val contents = successes.values.map { response -> contentOf(response, problems) }
        val found = contents.filterNotNull()
        val failures = (responses - successes.keys).values.flatMap { response ->
            scope.contentOf(response.content).keys
        }
        val readable = failures.filter { type ->
            !MediaTypes.isRange(type) && (MediaTypes.isJson(type) || isText(type))
        }
        val types = found.map { [type, _] -> type }
        val media = found.filter { [type, _] -> MediaTypes.isJson(type) }.map { [_, media] -> media }
        val written = media.map { content -> schemas.write(content.schema, SchemaUse.Output, problems) }.distinct()
        val isWrapped = written.isNotEmpty() && !(written.size == 1 && shapes.isObject(media.first().schema))
        val isStructured = media.isNotEmpty() && media.size == contents.size
        return ToolAnswer(
            accept = (types + readable).distinct(),
            output = written.takeIf { isStructured }?.let { all ->
                outputOf(
                    site = site,
                    written = all,
                    isWrapped = isWrapped,
                    problems = problems,
                )
            },
            isWrapped = isWrapped,
            mediaType = types.toSet().singleOrNull(),
            schemas = media.mapNotNull(MediaType::schema),
        )
    }

    private fun responsesOf(site: ToolSite): Map<String, Response> {
        val responses = site.operation.responses
        val declared = responses.entries.toList().sortedBy { [status, _] -> status.value }
        val resolved = declared.flatMap { [status, referable] ->
            listOfNotNull(scope.document.resolve(referable)).map { response -> status.value to response }
        }
        return resolved.toMap()
    }

    private fun contentOf(response: Response, problems: ToolProblems): Pair<String, MediaType>? {
        val content = scope.contentOf(response.content)
        val whole = content.filterNot { [type, media] -> isStreamed(type, media) }
        val json = whole.entries.firstOrNull { [type, _] -> MediaTypes.isJson(type) }
        val range = whole.entries.firstOrNull { [type, _] ->
            MediaTypes.isRange(type) &&
                MediaTypes.holds(
                    range = type,
                    type = JSON,
                )
        }
        val text = whole.entries.firstOrNull { [type, _] -> isText(type) }
        val chosen = json ?: range ?: text
        if (chosen == null && content.isNotEmpty()) {
            val what = "is a stream".takeIf { whole.isEmpty() } ?: "is neither JSON nor text"
            problems.add("its answer $what", response.location)
        }
        val type = JSON.takeIf { json == null && range != null }
        return chosen?.let { [declared, media] -> (type ?: declared.trim()) to media }
    }

    private fun outputOf(
        site: ToolSite,
        written: List<ToolSchema>,
        isWrapped: Boolean,
        problems: ToolProblems,
    ): ToolSchema? {
        val output = schemas.result(written, isWrapped)
        val isTooLarge = schemas.isTooLarge(output, SchemaUse.Output)
        if (isTooLarge) {
            problems.warn(
                CodegenCodes.TOOL_OUTPUT,
                "The tool of the operation ${site.name} says nothing about its result, whose schema is too large",
                site.operation.location,
            )
        }
        return output.takeUnless { isTooLarge }
    }

    private fun isStreamed(type: String, media: MediaType): Boolean =
        MediaTypes.essenceOf(type) in streams || media.itemSchema != null || media.extensions[Keywords.STREAM] != null

    private fun isText(type: String): Boolean {
        val essence = MediaTypes.essenceOf(type)
        return essence.startsWith(TEXT) && !MediaTypes.isRange(type) && !MediaTypes.isXml(type) && essence !in streams
    }
}
