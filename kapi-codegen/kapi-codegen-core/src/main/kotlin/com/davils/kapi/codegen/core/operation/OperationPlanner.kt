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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.operation.plan.BodyPlan
import com.davils.kapi.codegen.core.operation.plan.OperationPlan
import com.davils.kapi.codegen.core.operation.plan.ParameterPlan
import com.davils.kapi.codegen.core.operation.plan.ResponsePlan
import com.davils.kapi.codegen.core.operation.plan.StreamKind
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.codegen.core.options.GeneratorOptions
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.value.ExtensionName
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.PathTemplate
import com.davils.kapi.spec.openapi.resolve

private const val DEFAULT_GROUP: String = "Default"

private const val PAGES: String = "Pages"

private const val STREAM: String = "Stream"

private val inherited: Set<String> = setOf("toString", "hashCode")

internal class OperationPlanner(
    private val scope: PlanScope,
    options: GeneratorOptions,
    models: ModelPlanner,
) {
    private val parameters: ParameterPlanner = ParameterPlanner(scope, models)

    private val responses: ResponsePlanner = ResponsePlanner(scope, models)

    private val bodies: BodyPlanner = BodyPlanner(scope, models)

    private val pages: PagePlanner = PagePlanner(scope)

    private val security: SecurityPlanner = SecurityPlanner(scope)

    private val results: NameTable = NameTable(scope.findings)

    private val functions: MutableMap<String, NameTable> = mutableMapOf()

    private val prefix: String = options.typePrefix + options.apiName

    private val isServed: Boolean = Artifact.Server in options.artifacts

    private val groups: GroupNames = GroupNames(scope.findings, prefix)

    private val servers: ServerAudit? = ServerAudit(scope).takeIf { Artifact.Client in options.artifacts }

    private val isCriticalityDeclared: Boolean = scope.document.walk().any { element ->
        element is Operation && CriticalityPlanner.isDeclared(element)
    }

    fun plan(): List<OperationPlan> {
        val paths = scope.document.paths
        val items = paths?.items.orEmpty()
        val sorted = items.entries.sortedBy { [template, _] -> template.value }
        return sorted.flatMap { [template, item] -> operations(template, scope.document.resolve(item)) }
    }

    fun nameOf(method: String, path: String, operation: Operation): String {
        val fallback = method.lowercase() + " " + path
        val declared = declaredName(operation) ?: fallback
        return Identifiers.member(declared)
    }

    fun methodsOf(item: PathItem): List<Pair<String, Operation>> {
        val standard = item.operations.entries.sortedBy { [method, _] -> method.ordinal }
        val named = standard.map { [method, operation] -> method.keyword.uppercase() to operation }
        val additional = item.additionalOperations.entries.sortedBy { [method, _] -> method }
        val all = named + additional.map { [method, operation] -> method to operation }
        return all.filterNot { [_, operation] -> isIgnored(operation) }
    }

    fun declaredName(operation: Operation): String? = text(operation, Keywords.NAME) ?: operation.operationId

    fun isIgnored(operation: Operation): Boolean = operation.extensions.flag(Keywords.IGNORE).isTrue()

    fun planned(site: OperationSite): OperationPlan {
        val operation = site.operation
        val context = prefix + Identifiers.type(site.name)
        val planned = parameters.plan(context, site.item, operation)
        val body = bodies.plan(context, operation)
        val answers = responses.plan(context, operation)
        val paged = pages.plan(operation, planned, answers)
        claim(group = site.group, name = site.name, operation = operation)
        if (paged != null) claimPages(group = site.group, name = site.name, operation = operation)
        val isStreamed = answers.any { answer -> answer.stream != null }
        if (isStreamed) claimStream(group = site.group, name = site.name, operation = operation)
        claim(operation, planned, body)
        if (planned.isEmpty() && body == null && site.name in inherited) auditInherited(site)
        if (!site.isDelivery) servers?.audit(site)
        val upgrade = text(operation, Keywords.UPGRADE)
        if (upgrade != null) auditUpgrade(operation, planned, answers)
        val isStreaming = isStreamed || upgrade != null
        val criticality = CriticalityPlanner.plan(operation)
        if (isStreaming) auditStreaming(site.name, operation)
        return OperationPlan(
            name = site.name,
            group = site.group,
            result = context + "Result",
            method = site.method,
            path = site.path,
            parameters = planned,
            body = body,
            responses = answers,
            security = security.plan(operation, isInherited = !site.isDelivery),
            delivery = DeliveryPlanner.plan(site.method, operation, site.item),
            pages = paged,
            origin = operation.location,
            isDelivery = site.isDelivery,
            upgrade = upgrade,
            rateLimit = RateLimitPlanner.plan(operation),
            criticality = criticality,
            isStreaming = isStreaming,
            summary = operation.summary,
            description = operation.description,
        )
    }

    private fun auditInherited(site: OperationSite) {
        scope.findings.error(
            CodegenCodes.NAME_COLLISION,
            "The operation ${site.name} has the name of a function every Kotlin class inherits; " +
                "name it with ${Keywords.NAME}",
            site.operation.location,
        )
    }

    private fun auditStreaming(name: String, operation: Operation) {
        if (!isCriticalityDeclared || CriticalityPlanner.isDeclared(operation)) return
        scope.findings.warn(
            CodegenCodes.CRITICALITY_MISSING,
            "The operation $name streams and declares no ${Keywords.CRITICALITY}, which the document declares " +
                "on other operations",
            operation.location,
        )
    }

    private fun auditUpgrade(operation: Operation, parameters: List<ParameterPlan>, responses: List<ResponsePlan>) {
        val isStreamed = responses.any { response -> response.stream?.kind == StreamKind.Bytes }
        if (!isStreamed) {
            scope.findings.error(
                CodegenCodes.EXTENSION_VALUE,
                "${Keywords.UPGRADE} needs a response whose bytes are streamed",
                operation.location,
            )
        }
        if (parameters.any { parameter -> parameter.name == OperationPlan.INPUT }) {
            scope.findings.error(
                CodegenCodes.NAME_COLLISION,
                "A parameter becomes ${OperationPlan.INPUT}, which an upgraded operation writes after the switch; " +
                    "name it with ${Keywords.NAME}",
                operation.location,
            )
        }
    }

    private fun operations(template: PathTemplate, item: PathItem): List<OperationPlan> {
        val methods = methodsOf(item)
        if (isServed) methods.forEach { [_, operation] -> auditPath(template, operation) }
        return methods.map { [method, operation] ->
            val site = OperationSite(
                name = nameOf(method, template.value, operation),
                group = groups.of(item, operation, fallback = operation.tags.firstOrNull() ?: DEFAULT_GROUP),
                path = template.value,
                method = method,
                item = item,
                operation = operation,
            )
            planned(site)
        }
    }

    private fun auditPath(template: PathTemplate, operation: Operation) {
        if (PathTemplates.isRoutable(template.value)) return
        scope.findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The path ${template.value} cannot be served: two parameters without a text between them cannot be told " +
                "apart, and an empty segment in the middle is never matched",
            operation.location,
        )
    }

    private fun claim(group: String, name: String, operation: Operation) {
        val claim = NameClaim(name = name, origin = "The operation $name", location = operation.location)
        functions.getOrPut(group) { NameTable(scope.findings) }.claim(claim)
        results.claim(claim)
    }

    private fun claimStream(group: String, name: String, operation: Operation) {
        val origin = "The stream of the operation $name"
        val claim = NameClaim(name = name + STREAM, origin = origin, location = operation.location)
        functions.getOrPut(group) { NameTable(scope.findings) }.claim(claim)
    }

    private fun claimPages(group: String, name: String, operation: Operation) {
        val origin = "The pages of the operation $name"
        val claim = NameClaim(name = name + PAGES, origin = origin, location = operation.location)
        functions.getOrPut(group) { NameTable(scope.findings) }.claim(claim)
    }

    private fun claim(operation: Operation, parameters: List<ParameterPlan>, body: BodyPlan?) {
        val names = NameTable(scope.findings)
        parameters.forEach { [name, wireName] ->
            val origin = "The parameter $wireName"
            names.claim(NameClaim(name = name, origin = origin, location = operation.location))
        }
        val named = listOfNotNull(body?.range).map { BodyPlan.MEDIA_TYPE }
        named.forEach { name ->
            val claim = NameClaim(name = name, origin = "The media type of the body", location = operation.location)
            names.claim(claim)
        }
        body?.fields.orEmpty().forEach { [name, wireName] ->
            val origin = "The field $wireName"
            names.claim(NameClaim(name = name, origin = origin, location = operation.location))
        }
    }

    private fun text(element: Element, keyword: ExtensionName): String? = element.extensions.text(keyword).valueOrNull()
}
