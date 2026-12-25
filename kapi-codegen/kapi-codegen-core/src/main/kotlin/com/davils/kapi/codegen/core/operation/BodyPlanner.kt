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
import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.plan.Chunks
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.operation.plan.BodyKind
import com.davils.kapi.codegen.core.operation.plan.BodyPlan
import com.davils.kapi.codegen.core.operation.plan.StreamKind
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.content.RequestBody
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.resolve

private const val BYTES: String = "application/octet-stream"

private const val JSON: String = "application/json"

private const val XML: String = "application/xml"

private val json: TypeUse = TypeUse(TypeShape.Scalar(ScalarKind.Json))

private val bytes: TypeShape = TypeShape.External("kotlinx.io.bytestring.ByteString", serializer = null)

private val structured: Map<String, BodyKind> = mapOf(
    "multipart/" to BodyKind.Multipart,
    "application/x-www-form-urlencoded" to BodyKind.Form,
)

internal class BodyPlanner(private val scope: PlanScope, private val models: ModelPlanner) {
    private val fields: FieldPlanner = FieldPlanner(scope, models)

    private val binary: BinaryPlanner = BinaryPlanner(scope)

    private val xml: XmlBodies = XmlBodies(scope)

    private val types: MediaAudit = MediaAudit(scope.findings)

    fun plan(context: String, operation: Operation): BodyPlan? {
        val declared = listOfNotNull(operation.requestBody)
        val bodies = declared.mapNotNull { referable -> scope.document.resolve(referable) }
        val plans = bodies.flatMap { body ->
            val content = scope.contentOf(body.content)
            val ranked = content.entries.sortedBy { [type, _] -> kindOf(type).ordinal }
            ranked.take(1).forEach { [type, _] -> types.audit(content, kept = type, what = "the request body") }
            ranked.take(1).map { [type, media] -> plan(context + "Request", body, baseOf(type) to media) }
        }
        val body = plans.firstOrNull() ?: return null
        audit(operation, body)
        return body.copy(isPatch = isPatch(operation, body))
    }

    private fun audit(operation: Operation, body: BodyPlan) {
        if (!body.isNamed || !body.type.isNullable) return
        val range = shown(body.range.orEmpty())
        scope.findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The generator has no Kotlin for an optional body of the media range $range yet, whose media type " +
                "the caller has to name; require the body or name a media type",
            operation.location,
        )
    }

    private fun isPatch(operation: Operation, body: BodyPlan): Boolean {
        val isAsked = operation.extensions.flag(Keywords.TRI_STATE).isTrue()
        val named = body.type.shape as? TypeShape.Named
        val isObject = named?.kind == ModelKind.Object && named.packageName == null
        val isPatchable = body.kind == BodyKind.Json && isObject
        if (isAsked && !isPatchable) {
            scope.findings.error(
                CodegenCodes.OPERATION_UNSUPPORTED,
                "The generator has no Kotlin for ${Keywords.TRI_STATE} on a body that is no JSON object " +
                    "of this document yet",
                operation.location,
            )
        }
        return isAsked && isPatchable
    }

    private fun plan(context: String, body: RequestBody, entry: Pair<String, MediaType>): BodyPlan {
        val [type, media] = entry
        val isOptional = !body.isRequired
        val kind = BodyKind.Upload.takeIf { isUpload(media) } ?: kindOf(type)
        return when (kind) {
            BodyKind.Json -> {
                BodyPlan(
                    kind = kind,
                    type = typeOf(media, context, isOptional),
                    contentType = concrete(type, JSON),
                    range = rangeOf(type),
                )
            }

            BodyKind.Xml -> {
                xml(context, entry, isOptional)
            }

            BodyKind.Binary -> {
                BodyPlan(
                    kind = kind,
                    type = TypeUse(bytes, isNullable = isOptional),
                    contentType = concrete(type, BYTES),
                    content = binary.contentOf(type, media),
                    range = rangeOf(type),
                )
            }

            BodyKind.Form, BodyKind.Multipart -> {
                fields(
                    context = context,
                    kind = kind,
                    entry = type to media,
                    isOptional = isOptional,
                )
            }

            BodyKind.Upload -> {
                binary.unchecked(media)
                BodyPlan(
                    kind = kind,
                    type = TypeUse(Chunks.stream, isNullable = isOptional),
                    contentType = concrete(type, BYTES),
                    range = rangeOf(type),
                )
            }
        }
    }

    private fun isUpload(media: MediaType): Boolean {
        val kind = media.extensions.text(Keywords.STREAM).valueOrNull() ?: return false
        if (kind != StreamKind.Bytes.function) {
            scope.findings.error(
                CodegenCodes.EXTENSION_VALUE,
                "${Keywords.STREAM} on a request body streams bytes and nothing else",
                media.location,
            )
        }
        return kind == StreamKind.Bytes.function
    }

    private fun fields(context: String, kind: BodyKind, entry: Pair<String, MediaType>, isOptional: Boolean): BodyPlan {
        val form = fields.plan(context, entry.second, kind)
        return BodyPlan(
            kind = kind,
            type = json.copy(isNullable = isOptional),
            contentType = entry.first,
            fields = form.fields,
            known = form.known,
            dependencies = form.dependencies,
        )
    }

    private fun xml(context: String, entry: Pair<String, MediaType>, isOptional: Boolean): BodyPlan {
        val [type, media] = entry
        val raw = BodyPlan(
            kind = BodyKind.Binary,
            type = TypeUse(bytes, isNullable = isOptional),
            contentType = concrete(type, XML),
            range = rangeOf(type),
        )
        val schema = media.schema ?: return raw
        val use = typeOf(media, context, isOptional)
        xml.audit(schema, media, use)
        return raw.copy(kind = BodyKind.Xml, type = use)
    }

    private fun typeOf(media: MediaType, context: String, isOptional: Boolean): TypeUse {
        val schema = media.schema ?: return json.copy(isNullable = isOptional)
        val type = models.typeOf(schema, context)
        return type.copy(isNullable = type.isNullable || isOptional)
    }

    private fun kindOf(type: String): BodyKind {
        if (MediaTypes.isJson(type)) return BodyKind.Json
        val base = MediaTypes.essenceOf(type)
        val known = structured.filterKeys { prefix -> base.startsWith(prefix) }
        val markup = BodyKind.Xml.takeIf { MediaTypes.isXml(type) }
        return known.values.firstOrNull() ?: markup ?: BodyKind.Binary
    }

    private fun baseOf(type: String): String = type.substringBefore(';').trim()

    private fun concrete(type: String, fallback: String): String = type.takeUnless(MediaTypes::isRange) ?: fallback

    private fun rangeOf(type: String): String? = type.takeIf(MediaTypes::isRange)
}
