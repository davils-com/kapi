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

package com.davils.kapi.runtime.testing.contract.internal

import com.davils.kapi.runtime.testing.contract.ContractCodes
import com.davils.kapi.runtime.testing.contract.ExchangeSide
import com.davils.kapi.runtime.testing.mock.RecordedRequest
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.model.content.RequestBody
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement

private const val BODY: String = "body"

private val ignoredHeaders: Set<String> = setOf("accept", "content-type", "authorization")

internal class RequestCheck(
    private val context: CheckContext,
    private val findings: Findings,
    private val request: RecordedRequest,
    private val match: OperationMatch.Found,
) {
    private val side: ExchangeSide = ExchangeSide.Request

    private val values: ValueCheck = ValueCheck(
        context = context,
        findings = findings,
        side = side,
        invalid = ContractCodes.PARAMETER_INVALID,
        missing = ContractCodes.PARAMETER_MISSING,
    )

    suspend fun check() {
        val shapes = parameters().map(ParameterShape::of)
        val reader = ParameterReader(context = context, request = request, path = match.parameters, shapes = shapes)
        shapes.filterNot(::isIgnored).forEach { shape -> values.check(shape, reader.read(shape)) }
        val body = match.operation.requestBody
        body(declared = body?.let { found -> resolve(found, BODY) }, isDeclared = body != null)
    }

    private fun parameters(): List<Parameter> {
        val all = match.item.parameters + match.operation.parameters
        val resolved = all.mapNotNull { referable -> resolve(referable, "parameter") }
        val unique = resolved.associateBy { parameter -> parameter.name to parameter.placement }
        return unique.values.toList()
    }

    private inline fun <reified T : Element> resolve(referable: Referable<T>, subject: String): T? =
        context.resolved(referable = referable, findings = findings, side = side, subject = subject)

    private fun isIgnored(shape: ParameterShape): Boolean =
        shape.placement == ParameterPlacement.Header && shape.name.lowercase() in ignoredHeaders

    private suspend fun body(declared: RequestBody?, isDeclared: Boolean) {
        val isEmpty = request.body.size == 0
        if (isEmpty || declared == null) return absent(declared = declared, isDeclared = isDeclared, isEmpty = isEmpty)
        val content = ContentCheck(context, findings, side)
        content.check(
            content = declared.content,
            contentType = request.contentType,
            body = request.body,
            location = declared.location,
        )
    }

    private fun absent(declared: RequestBody?, isDeclared: Boolean, isEmpty: Boolean) {
        val isMissing = isEmpty && declared?.isRequired == true
        val isUndeclared = !isEmpty && !isDeclared
        if (isMissing) {
            findings.add(
                code = ContractCodes.BODY_MISSING,
                side = side,
                subject = BODY,
                message = "The required body is missing",
                location = declared.location,
            )
        }
        if (isUndeclared) {
            findings.add(
                code = ContractCodes.BODY_UNDECLARED,
                side = side,
                subject = BODY,
                message = "The operation declares no request body",
                location = match.operation.location,
            )
        }
    }
}
