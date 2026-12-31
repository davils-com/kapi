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
import com.davils.kapi.codegen.core.operation.ReservedHeaders
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.codegen.core.tool.plan.PlacedArgument
import com.davils.kapi.codegen.core.tool.plan.ToolArgument
import com.davils.kapi.codegen.core.tool.plan.ToolParameter
import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kapi.spec.openapi.export.SchemaUse
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement
import com.davils.kapi.spec.openapi.model.parameter.ParameterStyle
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

private const val FORM: String = "application/x-www-form-urlencoded"
private const val WHOLE_QUERY: String = "QueryText"
private val fields: Set<ParameterPlacement> = setOf(ParameterPlacement.Header, ParameterPlacement.Cookie)

@OptIn(DavilsInternal::class)
internal class ToolArguments(
    private val scope: PlanScope,
    private val schemas: ToolSchemas,
    private val shapes: ArgumentShapes,
) {
    fun of(site: ToolSite, problems: ToolProblems): List<PlacedArgument> {
        val declared = site.item.parameters + site.operation.parameters
        val resolved = declared.mapNotNull { referable -> scope.document.resolve(referable) }
        val effective = resolved.associateBy { parameter -> parameter.placement to parameter.name }
        val [owned, kept] = effective.values.partition(ReservedHeaders::isOwned)
        owned.forEach { parameter -> ignore(parameter, problems) }
        return kept.mapNotNull { parameter -> argument(parameter, problems) }
    }

    private fun ignore(parameter: Parameter, problems: ToolProblems) {
        problems.warn(
            CodegenCodes.PARAMETER_RESERVED_HEADER,
            "A tool sets the header ${shown(parameter.name)} itself and takes no argument for it",
            parameter.location,
        )
    }

    private fun argument(parameter: Parameter, problems: ToolProblems): PlacedArgument? {
        val isWhole = parameter.placement == ParameterPlacement.QueryString
        val found = whole(parameter).takeIf { isWhole } ?: single(parameter)
        if (found == null) {
            problems.add("the parameter ${shown(parameter.name)} is no text, list or flat object", parameter.location)
            return null
        }
        val [schema, placed] = found
        val written = schemas.write(schema, SchemaUse.Input, problems)
        val argument = ToolArgument(
            name = parameter.extensions.text(Keywords.NAME).valueOrNull() ?: parameter.name,
            isRequired = parameter.isRequired,
            schema = schemas.described(written, parameter.description),
        )
        return PlacedArgument(argument, placed)
    }

    private fun whole(parameter: Parameter): Pair<Schema?, ToolParameter>? {
        val entry = scope.contentOf(parameter.content).entries.singleOrNull() ?: return null
        val schema = entry.value.schema
        val isJson = MediaTypes.isJson(entry.key) && !MediaTypes.isRange(entry.key)
        val isFlat = schema != null && shapes.isObject(schema) && shapes.isFlat(schema)
        val isForm = MediaTypes.essenceOf(entry.key) == FORM && isFlat
        val place = WHOLE_QUERY.takeIf { isJson } ?: ParameterPlacement.Query.name.takeIf { isForm }
        val placed = place?.let { name ->
            ToolParameter(
                place = name,
                wireName = parameter.name,
                style = ParameterStyle.Form.name,
                isExploded = true,
            )
        }
        return placed?.let { found -> schema to found }
    }

    private fun single(parameter: Parameter): Pair<Schema?, ToolParameter>? {
        val schema = parameter.schema?.takeIf(shapes::isFlat)
        val isNamed = parameter.placement !in fields || FieldSyntax.isToken(parameter.name)
        val style = parameter.style ?: ParameterStyle.defaultFor(parameter.placement) ?: ParameterStyle.Simple
        val placed = ToolParameter(
            place = parameter.placement.name,
            wireName = parameter.name,
            style = style.name,
            isExploded = parameter.isExploded ?: (style == ParameterStyle.Form),
            isReservedAllowed = parameter.isReservedAllowed,
        )
        return schema?.takeIf { isNamed }?.let { found -> found to placed }
    }
}
