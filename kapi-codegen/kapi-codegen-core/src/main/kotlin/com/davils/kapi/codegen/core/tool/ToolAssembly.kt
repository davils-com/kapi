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
import com.davils.kapi.codegen.core.asyncapi.schema.JsonText
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.operation.CriticalityPlanner
import com.davils.kapi.codegen.core.operation.DeliveryPlanner
import com.davils.kapi.codegen.core.operation.SecurityPlanner
import com.davils.kapi.codegen.core.operation.plan.DeliveryPlan
import com.davils.kapi.codegen.core.operation.plan.SecurityPlan
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.codegen.core.tool.plan.PlacedArgument
import com.davils.kapi.codegen.core.tool.plan.ToolAnswer
import com.davils.kapi.codegen.core.tool.plan.ToolArgument
import com.davils.kapi.codegen.core.tool.plan.ToolBody
import com.davils.kapi.codegen.core.tool.plan.ToolCall
import com.davils.kapi.codegen.core.tool.plan.ToolHint
import com.davils.kapi.codegen.core.tool.plan.ToolParameter
import com.davils.kapi.codegen.core.tool.plan.ToolPlan
import com.davils.kapi.codegen.core.tool.plan.ToolSchema
import com.davils.kapi.spec.openapi.export.SchemaUse
import com.davils.kore.core.annotation.DavilsInternal

@OptIn(DavilsInternal::class)
internal class ToolAssembly(private val scope: PlanScope, private val schemas: ToolSchemas) {
    private val shapes: ArgumentShapes = ArgumentShapes(scope)
    private val arguments: ToolArguments = ToolArguments(scope, schemas, shapes)
    private val bodies: ToolBodies = ToolBodies(scope, schemas, shapes)
    private val answers: ToolAnswers = ToolAnswers(scope, schemas, shapes)
    private val sensitive: SensitiveValues = SensitiveValues(scope)

    fun planOf(site: ToolSite, mark: ToolMark, problems: ToolProblems): ToolPlan {
        val parameters = arguments.of(site, problems)
        val body = listOfNotNull(bodies.of(site, problems))
        val all = parameters.map(PlacedArgument::argument) + body.map(ToolBody::argument)
        val delivery = DeliveryPlanner.plan(site.method, site.operation, site.item)
        val hints = hintsOf(site, mark, isIdempotent = delivery.isIdempotent == true)
        val rules = ToolRules(site, mark, problems)
        rules.audit(all, hints)
        val shown = all.filter { argument -> isShown(argument, mark, rules.variables) }
        val sent = shown.map(ToolArgument::name).toSet() + mark.fixed.keys
        val answer = answers.of(site, problems)
        val input = schemas.input(shown)
        audit(site = site, input = input, answer = answer, problems = problems)
        return ToolPlan(
            name = mark.name ?: site.name,
            title = ToolTexts.titleOf(site, mark),
            description = ToolTexts.descriptionOf(site, mark, problems),
            hints = hints,
            isApprovalRequired = mark.isApprovalRequired,
            uri = mark.uri,
            call = callOf(site = site, delivery = delivery, answer = answer, problems = problems),
            parameters = placesOf(parameters, sent),
            fixed = mark.fixed.mapValues { [_, value] -> JsonText.text(value) },
            body = body.firstOrNull { found -> found.argument.name in sent },
            input = input,
            answer = answer,
        )
    }

    private fun callOf(site: ToolSite, delivery: DeliveryPlan, answer: ToolAnswer, problems: ToolProblems): ToolCall =
        ToolCall(
            operation = site.name,
            method = site.method,
            path = site.path,
            accept = answer.accept,
            security = securityOf(site, problems),
            delivery = delivery,
            criticality = CriticalityPlanner.plan(site.operation),
        )

    private fun placesOf(parameters: List<PlacedArgument>, sent: Set<String>): Map<String, ToolParameter> {
        val placed = parameters.associate { [argument, parameter] -> argument.name to parameter }
        return placed.filterKeys { name -> name in sent }
    }

    private fun isShown(argument: ToolArgument, mark: ToolMark, variables: Set<String>): Boolean {
        val isConcealed = argument.name in mark.hidden || argument.name in mark.fixed
        val isReached = !mark.isResource || argument.name in variables
        return !isConcealed && isReached
    }

    private fun hintsOf(site: ToolSite, mark: ToolMark, isIdempotent: Boolean): Map<ToolHint, Boolean> {
        val own = listOf(
            ToolHint.ReadOnly to site.isReading,
            ToolHint.Idempotent to (isIdempotent && !site.isReading),
        )
        return own.filter { [_, isSet] -> isSet }.toMap() + mark.hints
    }

    private fun audit(site: ToolSite, input: ToolSchema, answer: ToolAnswer, problems: ToolProblems) {
        val location = site.operation.location
        if (schemas.isTooLarge(input, SchemaUse.Input)) {
            problems.add("the schema of its arguments is too large", location)
        }
        if (sensitive.isShown(answer.schemas)) {
            problems.warn(
                CodegenCodes.TOOL_SENSITIVE,
                "The tool of the operation ${site.name} shows a model a value marked with ${Keywords.SENSITIVE}",
                location,
            )
        }
    }

    private fun securityOf(site: ToolSite, problems: ToolProblems): List<List<SecurityPlan>> {
        val findings = Findings()
        val planned = SecurityPlanner(scope, findings).plan(site.operation, isInherited = true)
        problems.take(findings)
        return planned
    }
}
