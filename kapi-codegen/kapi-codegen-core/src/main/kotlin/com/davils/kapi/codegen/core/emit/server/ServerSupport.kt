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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.emit.client.SignatureNames
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.operation.plan.OperationPlan
import com.davils.kapi.codegen.core.operation.plan.ParameterPlace
import com.davils.kapi.codegen.core.operation.plan.ParameterPlan
import com.davils.kapi.codegen.core.operation.plan.ResponsePlan
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kore.core.annotation.DavilsInternal

private val taken: Set<String> = setOf("input", "request", "response", "service", "form", "parts", "reply")

private val members: Set<String> = setOf("operations", "channels", "service")

internal class ServerSupport(private val findings: Findings) {
    fun audit(operations: List<OperationPlan>) {
        operations.forEach { operation ->
            if (!ServedPaths.isServed(operation.path)) misroute(operation)
            unsupported(operation).forEach { what -> refuse(operation, what) }
            val names = SignatureNames.of(operation).filter { name -> name in taken }
            names.forEach { name -> collide(operation, name) }
            if (operation.name in members) clash(operation)
            operation.responses.forEach { response -> audit(operation, response) }
        }
    }

    private fun audit(operation: OperationPlan, response: ResponsePlan) {
        val names = NameTable(findings)
        response.served.forEach { [name, wireName] ->
            val origin = "The header ${shown(wireName)}"
            names.claim(NameClaim(name = name, origin = origin, location = operation.origin))
        }
        val isChosen = response.body != null || response.stream != null || response.isRanged
        val omitted = (response.accept - listOfNotNull(response.written).toSet()).filterNot { isChosen }
        omitted.forEach { type ->
            findings.warn(
                CodegenCodes.MEDIA_TYPE_OMITTED,
                "The generated server never answers ${operation.name} with ${shown(type)}, because it writes the " +
                    "response ${response.name} as ${shown(response.written.orEmpty())}",
                operation.origin,
            )
        }
    }

    private fun unsupported(operation: OperationPlan): List<String> {
        val maps = operation.parameters.filter(::isSpreadMap)
        val upgrades = listOfNotNull(operation.upgrade)
        val headers = operation.responses
            .flatMap(ResponsePlan::served)
            .filterNot { header -> FieldSyntax.isToken(header.wireName) }
        val spread = maps.map { parameter ->
            "the parameter ${shown(parameter.wireName)}, a map spread over the query, on a server"
        }
        val upgraded = upgrades.map { "a connection that is upgraded on a server" }
        val untokened = headers.map { header ->
            "the response header ${shown(header.wireName)}, whose name is no token of HTTP, on a server"
        }
        return buildList {
            addAll(spread)
            addAll(upgraded)
            addAll(untokened)
        }
    }

    private fun isSpreadMap(parameter: ParameterPlan): Boolean {
        val isQuery = parameter.placement == ParameterPlace.Query || parameter.placement == ParameterPlace.Cookie
        val isSpread = parameter.isExploded && parameter.style != DEEP_OBJECT
        return parameter.type.shape is TypeShape.Entries && isQuery && isSpread
    }

    private fun refuse(operation: OperationPlan, what: String) {
        findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The generator has no Kotlin for $what yet",
            operation.origin,
        )
    }

    private fun misroute(operation: OperationPlan) {
        findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The server cannot route the path ${shown(operation.path)}: a path holds no *, ?, #, white space or " +
                "control character, and a parameter is named by ASCII letters, digits, -, _ and .",
            operation.origin,
        )
    }

    private fun collide(operation: OperationPlan, name: String) {
        findings.error(
            CodegenCodes.NAME_COLLISION,
            "A parameter of the operation ${operation.name} becomes $name, which the generated server uses itself; " +
                "name it with ${Keywords.NAME}",
            operation.origin,
        )
    }

    private fun clash(operation: OperationPlan) {
        findings.error(
            CodegenCodes.NAME_COLLISION,
            "The operation ${operation.name} has the name of a member of the generated routes; " +
                "name it with ${Keywords.NAME}",
            operation.origin,
        )
    }

    private companion object {
        const val DEEP_OBJECT: String = "DeepObject"
    }
}
