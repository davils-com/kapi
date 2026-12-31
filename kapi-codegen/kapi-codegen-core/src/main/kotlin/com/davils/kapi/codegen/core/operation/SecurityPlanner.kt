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
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.operation.plan.SecurityPlan
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.codegen.core.pipeline.place
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.security.ApiKeyScheme
import com.davils.kapi.spec.openapi.model.security.HttpScheme
import com.davils.kapi.spec.openapi.model.security.MutualTlsScheme
import com.davils.kapi.spec.openapi.model.security.OAuth2Scheme
import com.davils.kapi.spec.openapi.model.security.OpenIdConnectScheme
import com.davils.kapi.spec.openapi.model.security.SecurityRequirement
import com.davils.kapi.spec.openapi.model.security.SecurityScheme
import com.davils.kapi.spec.openapi.resolve

private const val BEARER: String = "Bearer"

private const val BASIC: String = "Basic"

private const val COMPONENT_DEPTH: Int = 3

private val componentPath: List<String> = listOf("components", "securitySchemes")

internal class SecurityPlanner(
    private val scope: PlanScope,
    private val findings: Findings = scope.findings,
) {
    private val components = scope.document.components

    private val schemes = components?.securitySchemes.orEmpty()

    fun plan(operation: Operation, isInherited: Boolean): List<List<SecurityPlan>> {
        val inherited = scope.document.security
            .takeIf { isInherited }
            .orEmpty()
        val requirements = operation.security ?: inherited
        return requirements.map { requirement -> alternative(operation, requirement) }
    }

    private fun alternative(operation: Operation, requirement: SecurityRequirement): List<SecurityPlan> =
        requirement.schemes.entries.mapNotNull { [key, scopes] ->
            val name = nameOf(requirement, key)
            val scheme = schemeOf(requirement, key)
            if (scheme == null) refuse(operation, key)
            if (scopes.isNotEmpty() && scheme is ApiKeyScheme) unenforced(operation, name)
            scheme?.let { found -> use(operation, name, found) }?.copy(scopes = scopes)
        }

    private fun schemeOf(requirement: SecurityRequirement, key: String): SecurityScheme? {
        val declared = schemes[key]?.let { referable -> scope.document.resolve(referable) }
        val referred = requirement.references[key]?.let { reference -> scope.document.resolve(reference) }
        return declared ?: referred as? SecurityScheme
    }

    private fun nameOf(requirement: SecurityRequirement, key: String): String {
        val target = requirement.references[key]?.target
        val tokens = target?.run { pointer.tokens }.orEmpty()
        val isLocal = target?.document == scope.document.place.document
        val isComponent = tokens.size == COMPONENT_DEPTH && tokens.take(2) == componentPath
        val name = tokens.lastOrNull().takeIf { isLocal && isComponent }
        return name?.takeIf { found -> found in schemes } ?: key
    }

    private fun unenforced(operation: Operation, name: String) {
        findings.warn(
            CodegenCodes.ROLE_UNENFORCED,
            "The generated server does not enforce the roles demanded of the API key ${shown(name)}: the operation " +
                "has to check the caller",
            operation.location,
        )
    }

    private fun refuse(operation: Operation, name: String) {
        findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The operation requires ${shown(name)}, which leads to no security scheme, so nothing could enforce it",
            operation.location,
        )
    }

    private fun use(operation: Operation, name: String, scheme: SecurityScheme): SecurityPlan? = when (scheme) {
        is HttpScheme -> http(operation, name, scheme)
        is ApiKeyScheme -> SecurityPlan(scheme = name, placement = scheme.placement.name, name = scheme.name)
        is OAuth2Scheme, is OpenIdConnectScheme -> SecurityPlan(scheme = name, placement = BEARER, name = null)
        is MutualTlsScheme -> SecurityPlan(scheme = name, placement = SecurityPlan.CERTIFICATE, name = null)
    }

    private fun http(operation: Operation, name: String, scheme: HttpScheme): SecurityPlan? {
        val placement = listOf(BEARER, BASIC).firstOrNull { known -> known.equals(scheme.scheme, ignoreCase = true) }
        if (placement == null) {
            findings.error(
                CodegenCodes.OPERATION_UNSUPPORTED,
                "The generator has no Kotlin for the HTTP scheme ${shown(scheme.scheme)} of ${shown(name)} yet",
                operation.location,
            )
        }
        return placement?.let { known -> SecurityPlan(scheme = name, placement = known, name = null) }
    }
}
