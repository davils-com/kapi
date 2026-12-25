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

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterReading
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kapi.runtime.testing.contract.ExchangeSide
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import com.davils.kapi.spec.openapi.model.content.MediaType as Content

internal class ValueCheck(
    private val context: CheckContext,
    private val findings: Findings,
    private val side: ExchangeSide,
    private val invalid: ViolationCode,
    private val missing: ViolationCode,
) {
    suspend fun check(shape: ParameterShape, reading: ParameterReading) {
        when (reading) {
            ParameterReading.Absent -> absent(shape)
            ParameterReading.Malformed -> report(shape, "The value does not have the form its style asks for")
            is ParameterReading.Present -> present(shape, reading.value)
        }
    }

    private fun absent(shape: ParameterShape) {
        if (!shape.isRequired) return
        findings.add(
            code = missing,
            side = side,
            subject = shape.subject,
            message = shape.missing,
            location = shape.location,
        )
    }

    private suspend fun present(shape: ParameterShape, value: ParameterValue) {
        val content = shape.content.entries.firstOrNull()
        val text = (value as? ParameterValue.Text)?.value
        if (content != null && text != null) return contentCheck(shape, content.key to content.value, text)
        val schema = shape.schema ?: return
        validate(shape, schema, context.values.json(schema, value))
    }

    private suspend fun contentCheck(shape: ParameterShape, content: Pair<String, Referable<Content>>, text: String) {
        val [key, referable] = content
        val resolved = context.resolved(
            referable = referable,
            findings = findings,
            side = side,
            subject = shape.subject,
        )
        val media = resolved ?: return
        val schema = media.schema
        val essence = MediaTypes.essenceOf(key)
        val isJson = MediaTypes.isJson(essence)
        val json = JsonText.parse(text).takeIf { isJson }
        val isForm = essence == MediaType.FormUrlEncoded.essence
        val form = context.values.form(schema, text).takeIf { isForm }
        val isMalformed = (isJson && json == null) || (isForm && form == null)
        if (isMalformed) return report(shape, "The value is no JSON".takeIf { isJson } ?: "The value is no form")
        schema?.let { found -> validate(shape, found, json ?: form ?: JsonPrimitive(text)) }
    }

    private suspend fun validate(shape: ParameterShape, schema: Schema, value: JsonElement) {
        val problems = context.schemas(side).validate(schema = schema, value = value, invalid = invalid)
        problems.forEach { [code, message, instance] ->
            findings.add(
                code = code,
                side = side,
                subject = shape.subject,
                message = message,
                location = shape.location,
                instance = instance,
            )
        }
    }

    private fun report(shape: ParameterShape, message: String) {
        findings.add(
            code = invalid,
            side = side,
            subject = shape.subject,
            message = message,
            location = shape.location,
        )
    }
}
