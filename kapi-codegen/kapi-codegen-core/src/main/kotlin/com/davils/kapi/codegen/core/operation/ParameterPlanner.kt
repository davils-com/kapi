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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.operation.plan.ParameterPlace
import com.davils.kapi.codegen.core.operation.plan.ParameterPlan
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement
import com.davils.kapi.spec.openapi.model.parameter.ParameterStyle
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

private val places: Map<ParameterPlacement, ParameterPlace> = mapOf(
    ParameterPlacement.Path to ParameterPlace.Path,
    ParameterPlacement.Query to ParameterPlace.Query,
    ParameterPlacement.Header to ParameterPlace.Header,
    ParameterPlacement.Cookie to ParameterPlace.Cookie,
)

private const val FORM: String = "application/x-www-form-urlencoded"

private val fields: Set<ParameterPlacement> = setOf(ParameterPlacement.Header, ParameterPlacement.Cookie)

private val owned: Set<String> = setOf("accept", "content-type", "authorization")

internal class ParameterPlanner(private val scope: PlanScope, private val models: ModelPlanner) {
    private val types: ParameterTypes = ParameterTypes(scope)

    private val names: ClientNames = ClientNames(scope.findings)

    fun plan(context: String, item: PathItem, operation: Operation): List<ParameterPlan> {
        val declared = item.parameters + operation.parameters
        val resolved = declared.mapNotNull { referable -> scope.document.resolve(referable) }
        val effective = resolved.associateBy { parameter -> parameter.placement to parameter.name }
        val [whole, single] = effective.values.partition { parameter ->
            parameter.placement == ParameterPlacement.QueryString
        }
        val strings = whole.mapNotNull { parameter -> queryString(context, parameter) }
        val [ignored, kept] = single.partition(::isOwned)
        ignored.forEach(::ignore)
        return kept.map { parameter -> parameter(context, parameter) } + strings
    }

    private fun isOwned(parameter: Parameter): Boolean =
        parameter.placement == ParameterPlacement.Header && parameter.name.lowercase() in owned

    private fun queryString(context: String, parameter: Parameter): ParameterPlan? {
        val content = scope.contentOf(parameter.content).entries.singleOrNull()
        val name = nameOf(parameter)
        val queried = content?.let { entry -> queried(context + Identifiers.type(name), entry) }
        if (queried == null) {
            scope.findings.error(
                CodegenCodes.OPERATION_UNSUPPORTED,
                "The parameter ${shown(parameter.name)} takes the whole query string, which the generator " +
                    "supports only as an object in $FORM or as a value in JSON",
                parameter.location,
            )
            return null
        }
        names.audit(name, "The parameter ${shown(parameter.name)}", parameter.location)
        val [type, mediaType] = queried
        return ParameterPlan(
            name = name,
            wireName = parameter.name,
            placement = ParameterPlace.QueryString,
            style = ParameterStyle.Form.name,
            isExploded = true,
            type = type.copy(isNullable = type.isNullable || !parameter.isRequired),
            isQuoted = false,
            mediaType = mediaType,
        )
    }

    private fun queried(context: String, entry: Map.Entry<String, MediaType>): Pair<TypeUse, String>? {
        val declared = entry.key.trim()
        val isJson = MediaTypes.isJson(declared) && !MediaTypes.isRange(declared)
        val isForm = MediaTypes.essenceOf(declared) == FORM
        val schema = entry.value.schema?.takeIf { isForm || isJson } ?: return null
        val use = models.typeOf(schema, context)
        val isFields = types.isFields(use.shape) && use.shape !is TypeShape.Entries
        val mediaType = declared.takeIf { isJson } ?: FORM
        return use.takeIf { isJson || isFields }?.let { found -> found to mediaType }
    }

    private fun ignore(parameter: Parameter) {
        scope.findings.warn(
            CodegenCodes.PARAMETER_RESERVED_HEADER,
            "The generated client sets the header ${shown(parameter.name)} itself and takes no parameter for it",
            parameter.location,
        )
    }

    private fun parameter(context: String, parameter: Parameter): ParameterPlan {
        val name = nameOf(parameter)
        val style = parameter.style ?: ParameterStyle.defaultFor(parameter.placement) ?: ParameterStyle.Simple
        val type = typeOf(context + Identifiers.type(name), parameter)
        names.audit(name, "The parameter ${shown(parameter.name)}", parameter.location)
        audit(parameter, type)
        return ParameterPlan(
            name = name,
            wireName = parameter.name,
            placement = places.getValue(parameter.placement),
            style = style.name,
            isExploded = parameter.isExploded ?: (style == ParameterStyle.Form),
            type = type,
            isQuoted = types.isQuoted(type.shape),
            isReservedAllowed = parameter.isReservedAllowed,
            default = defaultOf(parameter).takeIf { type.isNullable },
        )
    }

    private fun defaultOf(parameter: Parameter): String? {
        val schema = parameter.schema as? SchemaDefinition
        val target = schema?.reference?.let(scope::targetOf) as? SchemaDefinition
        val value = schema?.default ?: target?.default
        return value?.toString()
    }

    private fun audit(parameter: Parameter, type: TypeUse) {
        val isField = parameter.placement in fields
        if (isField && !FieldSyntax.isToken(parameter.name)) {
            scope.findings.error(
                CodegenCodes.OPERATION_UNSUPPORTED,
                "The generator has no Kotlin for the parameter ${shown(parameter.name)} yet, whose name is no token " +
                    "of HTTP, as the name of a header or a cookie has to be",
                parameter.location,
            )
        }
        val isText = (type.shape as? TypeShape.Scalar)?.kind == ScalarKind.Text
        if (parameter.isEmptyValueAllowed && !isText) {
            scope.findings.warn(
                CodegenCodes.PARAMETER_EMPTY_VALUE,
                "The generated server refuses the parameter ${shown(parameter.name)} without a value, which " +
                    "allowEmptyValue allows, because an empty text is no value of its type",
                parameter.location,
            )
        }
    }

    private fun nameOf(parameter: Parameter): String {
        val declared = parameter.extensions.text(Keywords.NAME).valueOrNull()
        return declared ?: Identifiers.member(parameter.name)
    }

    private fun typeOf(context: String, parameter: Parameter): TypeUse {
        val use = parameter.schema?.let { schema -> models.typeOf(schema, context) }
        val supported = use?.takeIf { type -> isSupported(type.shape) }
        if (supported == null) {
            scope.findings.error(
                CodegenCodes.OPERATION_UNSUPPORTED,
                "The generator has no Kotlin for the parameter ${shown(parameter.name)} yet, which is no text, " +
                    "list or flat object",
                parameter.location,
            )
        }
        val type = supported ?: TypeUse(TypeShape.Scalar(ScalarKind.Text))
        return type.copy(isNullable = type.isNullable || !parameter.isRequired)
    }

    private fun isSupported(shape: TypeShape): Boolean =
        types.isText(shape) || types.isTexts(shape) || types.isFields(shape)
}
