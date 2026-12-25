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
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.codegen.core.model.plan.ModelPlan
import com.davils.kapi.codegen.core.model.plan.PropertyPlan
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.pipeline.shown

private const val WRITE: String = "Write"

private const val PATCH: String = "Patch"

internal class ModelPatches(private val scope: PlanScope) {
    fun plan(models: List<ModelPlan>, bodies: List<TypeUse>): List<ModelPlan> {
        val objects = models.filterIsInstance<ModelPlan.ObjectPlan>().associateBy(ModelPlan::name)
        val sources = sources(objects, bodies)
        sources.forEach { plan ->
            scope.claimName(name = nameOf(plan.name), origin = "The patch shape of ${plan.name}")
        }
        return sources.map(::patch)
    }

    fun patched(use: TypeUse): TypeUse = when (val shape = use.shape) {
        is TypeShape.Named -> named(use, shape)
        is TypeShape.Entries -> use.copy(shape = TypeShape.Entries(patched(shape.value).copy(isNullable = true)))
        is TypeShape.Scalar, is TypeShape.External, is TypeShape.Items -> use
    }

    private fun named(use: TypeUse, shape: TypeShape.Named): TypeUse {
        val isObject = shape.kind == ModelKind.Object && shape.packageName == null
        return use.takeUnless { isObject } ?: use.copy(shape = shape.copy(name = nameOf(shape.name)))
    }

    private fun sources(
        objects: Map<String, ModelPlan.ObjectPlan>,
        bodies: List<TypeUse>,
    ): List<ModelPlan.ObjectPlan> {
        val found = linkedMapOf<String, ModelPlan.ObjectPlan>()
        val open = ArrayDeque(bodies.mapNotNull(::nestedOf))
        while (open.isNotEmpty()) {
            val plan = objects[open.removeFirst().name]?.takeIf { source -> source.name !in found } ?: continue
            found[plan.name] = plan
            open += plan.properties.mapNotNull { property -> nestedOf(plan, property) }
        }
        return found.values.toList()
    }

    private fun nestedOf(plan: ModelPlan.ObjectPlan, property: PropertyPlan): TypeShape.Named? {
        val nested = nestedOf(property.type) ?: return null
        val isForeign = nested.packageName != null && nested.kind == ModelKind.Object
        if (nested.kind == ModelKind.Union) refuse(plan, property, "a choice between several schemas")
        if (isForeign) refuse(plan, property, "a model of another document")
        return nested
    }

    private fun nestedOf(use: TypeUse): TypeShape.Named? = when (val shape = use.shape) {
        is TypeShape.Named -> shape
        is TypeShape.Entries -> nestedOf(shape.value)
        is TypeShape.Scalar, is TypeShape.External, is TypeShape.Items -> null
    }

    private fun refuse(plan: ModelPlan.ObjectPlan, property: PropertyPlan, what: String) {
        scope.findings.error(
            CodegenCodes.OPERATION_UNSUPPORTED,
            "The generator has no Kotlin for ${Keywords.TRI_STATE} on the property ${shown(property.jsonName)}, " +
                "which is $what, because a patch of it could not tell an absent property from a null one",
            scope.locationOf(plan.origin),
        )
    }

    private fun patch(plan: ModelPlan.ObjectPlan): ModelPlan.ObjectPlan {
        if (plan.dependencies.isNotEmpty()) unchecked(plan)
        return plan.copy(
            name = nameOf(plan.name),
            properties = plan.properties.map { property ->
                property.copy(type = patched(property.type), isPatch = true)
            },
            dependencies = emptyList(),
            unions = emptyList(),
        )
    }

    private fun unchecked(plan: ModelPlan.ObjectPlan) {
        scope.findings.warn(
            CodegenCodes.SCHEMA_UNCHECKED,
            "The generated validate() does not check dependentRequired of a patch, which leaves out what it keeps",
            scope.locationOf(plan.origin),
        )
    }

    private fun nameOf(name: String): String = name.removeSuffix(WRITE) + PATCH
}
