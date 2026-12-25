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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.core.node.string
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private val replacedKeys: Set<String> = setOf(
    SwaggerKeys.CONSUMES,
    SwaggerKeys.PRODUCES,
    SwaggerKeys.SCHEMES,
    Keys.PARAMETERS,
    Keys.RESPONSES,
)

internal class OperationUpgrade(private val context: UpgradeContext) {
    fun upgraded(place: Located, inherited: List<Located>): YamlNode {
        val operation = place.node as? YamlNode.Mapping ?: return place.node
        val declared = Located.items(operation[Keys.PARAMETERS], place.pointer.child(Keys.PARAMETERS))
        val [own, others] = declared.partition { parameter -> context.isBody(parameter.node) }
        val [contentTypes, plain] = others.partition { parameter ->
            SwaggerKeys.isContentType(context.resolved(parameter.node))
        }
        val consumes = typesOf(contentTypes) ?: Trees.texts(operation[SwaggerKeys.CONSUMES]) ?: context.consumes
        val produces = Trees.texts(operation[SwaggerKeys.PRODUCES]) ?: context.produces
        val list = operation[Keys.PARAMETERS]?.let { node ->
            context.parametersOf(node, place.pointer.child(Keys.PARAMETERS), plain)
        }
        val parameters = list?.takeIf { declared.isEmpty() || plain.isNotEmpty() }
        val responses = operation[Keys.RESPONSES]?.let { found ->
            responsesOf(Located(found, place.pointer.child(Keys.RESPONSES)), produces)
        }
        val schemes = Trees.texts(operation[SwaggerKeys.SCHEMES])
        val upgraded = Trees.entries(
            Keys.PARAMETERS to parameters,
            Keys.REQUEST_BODY to bodyOf(merged(own, inherited), consumes),
            Keys.RESPONSES to responses,
            Keys.SERVERS to schemes?.let(context.servers::ofOperation),
        )
        return Trees.mappingAt(operation, Trees.without(operation, replacedKeys) + upgraded)
    }

    private fun responsesOf(place: Located, produces: List<String>): YamlNode {
        val isCommon = produces == context.produces
        return Trees.keyed(place.node) { status, response ->
            val declared = Located(response, place.pointer.child(status))
            context.responses.upgraded(declared.takeIf { isCommon } ?: produced(declared), produces)
        }
    }

    private fun produced(response: Located): Located {
        val reference = ReferenceUpgrade.referenceOf(response.node) ?: return response
        val shared = context.responseOf(reference)
        if (shared == null) {
            val message = "The response keeps the types its own document produces, not those of the operation"
            context.notes.lost(response, message)
        }
        return shared?.takeIf { found -> found.node[Keys.SCHEMA] != null } ?: response
    }

    private fun merged(own: List<Located>, inherited: List<Located>): List<Located> {
        val identities = OrderedSet(own.map(::identityOf))
        return own + inherited.filterNot { parameter -> identityOf(parameter) in identities }
    }

    private fun identityOf(parameter: Located): String {
        val resolved = context.resolved(parameter.node)
        val placement = resolved[Keys.IN].string().orEmpty()
        if (placement == SwaggerKeys.BODY) return placement
        return "$placement:${resolved[Keys.NAME].string().orEmpty()}"
    }

    private fun bodyOf(parameters: List<Located>, consumes: List<String>): YamlNode? {
        val resolved = parameters.map { [node, pointer] -> Located(context.resolved(node), pointer) }
        val body = resolved.firstOrNull { parameter -> placementOf(parameter) == SwaggerKeys.BODY }
        body?.let { found -> resolved.filterNot { other -> other === found }.forEach(::reportSecond) }
        val fields = resolved.filter { parameter -> placementOf(parameter) == SwaggerKeys.FORM_DATA }
        val upgraded = body?.let { found -> context.bodies.fromBody(found.node, consumes) }
        return upgraded ?: formOf(distinct(fields), consumes)
    }

    private fun reportSecond(parameter: Located) {
        val message = "An operation with a body parameter has no second body and no form fields"
        context.notes.wrong(DiagnosticCodes.PARAMETER_DUPLICATE, message, parameter)
    }

    private fun distinct(fields: List<Located>): List<Located> {
        val names = OrderedSet<String>()
        val [first, repeated] = fields.partition { field -> names.add(nameOf(field)) }
        repeated.filter { field -> field.node[Keys.NAME] != null }.forEach { field ->
            val message = "The form field '${nameOf(field)}' is declared twice"
            context.notes.wrong(DiagnosticCodes.PARAMETER_DUPLICATE, message, field)
        }
        return first
    }

    private fun nameOf(parameter: Located): String = parameter.node[Keys.NAME].string().orEmpty()

    private fun formOf(fields: List<Located>, consumes: List<String>): YamlNode? {
        if (fields.isEmpty()) return null
        fields.filter { field -> Trees.isTrue(field.node[Keys.ALLOW_EMPTY_VALUE]) }.forEach { field ->
            context.notes.lost(field, "${Keys.ALLOW_EMPTY_VALUE} of a form field has no equivalent in OpenAPI 3")
        }
        return context.bodies.fromForm(fields, consumes)
    }

    private fun placementOf(parameter: Located): String? = parameter.node[Keys.IN].string()

    private fun typesOf(contentTypes: List<Located>): List<String>? {
        val declared = contentTypes.flatMap { parameter ->
            val types = Trees.texts(context.resolved(parameter.node)[Keys.ENUM]).orEmpty()
            context.budget.spend(types.size.toLong())
            types
        }
        return declared.distinct().takeIf { types -> types.isNotEmpty() }
    }
}
