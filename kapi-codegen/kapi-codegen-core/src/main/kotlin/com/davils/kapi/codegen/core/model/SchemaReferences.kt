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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

private const val MOST_REFERENCES: Int = 32

private val json: TypeUse = TypeUse(TypeShape.Scalar(ScalarKind.Json))

internal class SchemaReferences(private val scope: PlanScope, private val types: SchemaTypes) {
    private val markers: SchemaMarkers = SchemaMarkers(scope)

    private val following: MutableSet<String> = linkedSetOf()

    fun referenced(definition: SchemaDefinition): TypeUse? {
        val reference = definition.reference?.takeUnless { SchemaKinds.isNarrowed(definition) }
        return reference?.let(::resolved)
    }

    private fun resolved(reference: Reference): TypeUse {
        val [key, schema] = scope.located(reference) ?: return foreign(reference)
        scope.auditReference(reference)
        return followed(reference, key) { component(key, schema) }
    }

    fun component(key: String, schema: Schema): TypeUse {
        val name = scope.names.getValue(key)
        val kind = SchemaKinds.kindOf(schema) ?: return types.typeOf(schema, name)
        val definition = schema as? SchemaDefinition
        val isNullable = definition != null && SchemaKinds.isNullable(definition)
        val isSensitive = markers.isSensitive(schema)
        return TypeUse(TypeShape.Named(name, kind), isNullable = isNullable, isSensitive = isSensitive)
    }

    private fun foreign(reference: Reference): TypeUse {
        val named = scope.foreign(reference) ?: return refused(reference, "points at something")
        return TypeUse(named)
    }

    private fun followed(reference: Reference, key: String, resolve: () -> TypeUse): TypeUse {
        val isLong = following.size >= MOST_REFERENCES
        val problem = "leads through more than $MOST_REFERENCES others, as does".takeIf { isLong }
            ?: "leads back to itself and never reaches a type, as does".takeIf { key in following }
        if (problem != null) return refused(reference, problem)
        following += key
        val use = resolve()
        following.remove(key)
        return use
    }

    private fun refused(reference: Reference, problem: String): TypeUse {
        scope.findings.error(
            CodegenCodes.REFERENCE_UNSUPPORTED,
            "The reference ${shown(reference.text)} $problem other than a schema in the components of this document",
            reference.location,
        )
        return json
    }
}
