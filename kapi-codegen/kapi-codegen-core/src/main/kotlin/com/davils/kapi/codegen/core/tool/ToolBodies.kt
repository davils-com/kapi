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

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.tool.plan.ToolArgument
import com.davils.kapi.codegen.core.tool.plan.ToolBody
import com.davils.kapi.spec.openapi.export.SchemaUse
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.content.RequestBody
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

private const val BODY: String = "body"
private const val JSON: String = "application/json"
private const val FORM: String = "application/x-www-form-urlencoded"

@OptIn(DavilsInternal::class)
internal class ToolBodies(
    private val scope: PlanScope,
    private val schemas: ToolSchemas,
    private val shapes: ArgumentShapes,
) {
    fun of(site: ToolSite, problems: ToolProblems): ToolBody? {
        val declared = listOfNotNull(site.operation.requestBody)
        val body = declared.firstNotNullOfOrNull { referable -> scope.document.resolve(referable) } ?: return null
        val content = scope.contentOf(body.content)
        val json = content.entries.firstOrNull { [type, _] -> MediaTypes.isJson(type) }
        val form = content.entries.firstOrNull { [type, _] -> MediaTypes.essenceOf(type) == FORM }
        val isLost = content.isNotEmpty() && json == null && form == null
        if (isLost) problems.add("its request body is neither JSON nor a form", body.location)
        val isPatch = site.operation.extensions
            .flag(Keywords.TRI_STATE)
            .isTrue()
        val use = SchemaUse.Patch.takeIf { isPatch } ?: SchemaUse.Input
        val sent = json?.let { [type, media] ->
            json(
                type,
                argument(
                    body = body,
                    media = media,
                    use = use,
                    problems = problems,
                ),
            )
        }
        return sent
            ?: form?.let { [_, media] ->
                form(
                    media,
                    argument(
                        body = body,
                        media = media,
                        use = SchemaUse.Input,
                        problems = problems,
                    ),
                    problems,
                )
            }
    }

    private fun json(type: String, argument: ToolArgument): ToolBody {
        val concrete = type.trim().takeUnless(MediaTypes::isRange) ?: JSON
        return ToolBody(argument = argument, mediaType = concrete, jsonFields = emptyList())
    }

    private fun form(media: MediaType, argument: ToolArgument, problems: ToolProblems): ToolBody {
        val properties = shapes.propertiesOf(media.schema)
        if (!shapes.isObject(media.schema)) problems.add("its form is no object", media.location)
        properties.filterValues(shapes::isBinary).forEach { [name, schema] ->
            problems.add("the field ${shown(name)} of its form is a file", schema.location)
        }
        media.encoding.forEach { [name, encoding] ->
            val isPlain = encoding.style == null && encoding.isExploded == null && encoding.headers.isEmpty()
            val isKnown = isPlain && !encoding.isReservedAllowed
            if (!isKnown) {
                problems.add(
                    "the field ${shown(name)} of its form has an encoding of its own",
                    encoding.location,
                )
            }
        }
        return ToolBody(
            argument = argument,
            mediaType = null,
            jsonFields = properties.filterValues(shapes::isJson).keys.sorted(),
        )
    }

    private fun argument(body: RequestBody, media: MediaType, use: SchemaUse, problems: ToolProblems): ToolArgument {
        val written = schemas.write(media.schema, use, problems)
        return ToolArgument(
            name = BODY,
            isRequired = body.isRequired,
            schema = schemas.described(written, body.description),
        )
    }
}
