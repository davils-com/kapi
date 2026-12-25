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

import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.codegen.core.emit.UnionEmitter
import com.davils.kapi.codegen.core.model.plan.ModelPlan
import com.davils.kapi.codegen.core.model.plan.UnionMemberPlan
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.Discriminator
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class UnionPlanner(private val scope: PlanScope, private val composition: Composition) {
    private val shared: SharedShape = SharedShape(scope, composition)

    private val family: SchemaFamily = SchemaFamily(scope)

    fun plan(name: String, definition: SchemaDefinition): ModelPlan.UnionPlan {
        val alternatives = SchemaKinds.alternativesOf(definition)
        val chosen = alternatives.mapNotNull(::member)
        val shapes = (chosen.takeIf { alternatives.isNotEmpty() } ?: extending(definition)).toMap()
        val fallback = definition.discriminator?.let { found -> fallback(definition, found, shapes.keys) }
        val serializer = UnionEmitter.serializerOf(name)
        scope.claimName(name = serializer, origin = "The serializer of $name", location = definition.location)
        SchemaSupport.report(scope, definition, checked = SchemaKeywords.objects + SchemaKeywords.choices)
        if (alternatives.isNotEmpty()) shared.audit(definition, shapes)
        return ModelPlan.UnionPlan(
            name = name,
            origin = scope.originOf(definition),
            discriminator = definition.discriminator?.propertyName,
            members = members(definition, shapes),
            isExclusive = definition.oneOf.isNotEmpty(),
            description = SchemaKinds.describe(definition),
            fallback = fallback?.let(scope.names::getValue),
        )
    }

    private fun fallback(definition: SchemaDefinition, discriminator: Discriminator, members: Set<String>): String? {
        val target = discriminator.defaultMapping ?: return null
        val key = scope.mappedKey(definition, target)
        val isForeign = members.isNotEmpty() && key !in members
        if (isForeign) scope.unsupported(definition, "a defaultMapping to ${shown(target)}, which is no member")
        return key.takeIf { found -> found in members }
    }

    private fun members(definition: SchemaDefinition, shapes: Map<String, ObjectShape>): List<UnionMemberPlan> {
        val discriminator = definition.discriminator ?: return deduced(definition, shapes)
        return tagged(definition, shapes, discriminator)
    }

    private fun extending(definition: SchemaDefinition): List<Pair<String, ObjectShape>> {
        val base = family.keyOf(definition)
        val descendants = base?.let(family::descendants).orEmpty()
        val [shaped, others] = descendants.partition { key -> shaped(key) != null }
        if (shaped.isEmpty()) {
            scope.unsupported(definition, "a discriminator on a schema that nothing extends or chooses from")
        }
        val own = listOfNotNull(base?.takeIf { key -> shaped.isNotEmpty() && isNamed(definition, key) })
        (own + others).forEach { key ->
            scope.omitted(definition, "the schema ${shown(key)} itself, which is a union of the schemas that extend it")
        }
        return shaped.mapNotNull(::shaped)
    }

    private fun isNamed(definition: SchemaDefinition, key: String): Boolean {
        val discriminator = definition.discriminator
        val tag = definition.properties[discriminator?.propertyName] as? SchemaDefinition
        val target = tag?.reference?.let(scope::componentOf) as? SchemaDefinition
        val values = (target ?: tag)?.enumeration ?: return true
        return values.any { value -> (value as? Value.Text)?.value == key }
    }

    private fun member(alternative: Schema): Pair<String, ObjectShape>? {
        val reference = (alternative as? SchemaDefinition)?.reference
        reference?.let(scope::auditReference)
        val shaped = reference?.let(scope::keyOf)?.let(::shaped)
        if (shaped == null) scope.unsupported(alternative, "a union with a member that is no object in the components")
        return shaped
    }

    private fun shaped(key: String): Pair<String, ObjectShape>? {
        val target = scope.component(key) as? SchemaDefinition
        val isObject = target != null && SchemaKinds.kindOf(target) == ModelKind.Object
        val model = target?.takeIf { isObject } ?: return null
        return key to composition.shapeOf(model)
    }

    private fun tagged(
        definition: SchemaDefinition,
        shapes: Map<String, ObjectShape>,
        discriminator: Discriminator,
    ): List<UnionMemberPlan> {
        val isDefaulted = discriminator.defaultMapping != null
        val untagged = shapes.filterValues { shape -> !isDefaulted && discriminator.propertyName !in shape.required }
        untagged.keys.forEach { key ->
            val property = shown(discriminator.propertyName)
            scope.unsupported(definition, "a union whose member ${shown(key)} does not require $property")
        }
        val mapped = discriminator.mapping.mapValues { [_, target] -> scope.mappedKey(definition, target) }
        val foreign = mapped.filterValues { key -> key !in shapes }
        foreign.keys.forEach { value ->
            scope.unsupported(definition, "a discriminator that maps ${shown(value)} to no member")
        }
        val byMember = mapped.keys.groupBy(mapped::get)
        return shapes.keys.flatMap { key ->
            val own = listOf(key).filter { name -> name !in mapped }
            (byMember[key].orEmpty() + own).map { value -> UnionMemberPlan(value, scope.names.getValue(key)) }
        }
    }

    private fun deduced(definition: SchemaDefinition, shapes: Map<String, ObjectShape>): List<UnionMemberPlan> {
        val names = shapes.values.flatMap { shape -> shape.properties.keys }
        val shares = names.groupingBy { name -> name }.eachCount()
        return shapes.entries.mapNotNull { [key, shape] ->
            val own = shape.required.firstOrNull { property ->
                val others = shares.getOrDefault(property, 0) - shape.properties.keys.count(property::equals)
                others == 0
            }
            deducedMember(definition, key, own)
        }
    }

    private fun deducedMember(definition: SchemaDefinition, key: String, own: String?): UnionMemberPlan? {
        if (own == null) {
            scope.unsupported(definition, "a union whose member ${shown(key)} has no required property the others lack")
            return null
        }
        return UnionMemberPlan(value = own, type = scope.names.getValue(key))
    }
}
