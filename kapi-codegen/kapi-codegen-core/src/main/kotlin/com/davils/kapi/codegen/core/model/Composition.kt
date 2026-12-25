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

import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import java.util.IdentityHashMap

private const val MOST_REFERENCES: Int = 16

private const val DEEPEST: Int = 128

private const val REFERENCE: String = $$"$ref"

private const val EXCESS: String =
    "allOf that copies many times more inherited properties into the classes than the document declares"

private val empty: ObjectShape = ObjectShape(emptyMap(), emptySet())

internal class Composition(private val scope: PlanScope) {
    private val composing: MutableMap<SchemaDefinition, Unit> = IdentityHashMap()

    private val composed: MutableMap<SchemaDefinition, ObjectShape> = IdentityHashMap()

    private val budget: InheritanceBudget = InheritanceBudget()

    fun shapeOf(definition: SchemaDefinition): ObjectShape {
        val known = composed[definition]
        return known ?: refusalOf(definition)?.let { what -> refused(definition, what) } ?: composedOf(definition)
    }

    private fun refusalOf(definition: SchemaDefinition): String? {
        val isCircular = definition in composing
        val isDeep = composing.size >= DEEPEST
        return "allOf that leads back to itself".takeIf { isCircular }
            ?: "allOf that inherits through more than $DEEPEST schemas".takeIf { isDeep }
    }

    private fun composedOf(definition: SchemaDefinition): ObjectShape {
        composing[definition] = Unit
        val reference = definition.reference
        reference?.let(scope::auditReference)
        val target = reference?.let(scope::componentOf)
        val members = listOfNotNull(target) + definition.allOf
        val own = own(definition)
        budget.grant(own)
        val shape = members.fold(own) { shape, member ->
            merged(owner = definition, first = shape, second = member(member))
        }
        composing -= definition
        composed[definition] = shape
        return shape
    }

    private fun own(definition: SchemaDefinition): ObjectShape {
        val others = definition.additionalProperties
        val isClosed = (others as? FixedSchema)?.isAccepting == false
        val isTyped = !isClosed && !SchemaKeywords.acceptsAll(others)
        if (isTyped && definition.properties.isEmpty()) {
            scope.unsupported(definition, "additionalProperties with a schema next to properties")
        }
        if (isOpen(definition)) {
            scope.omitted(definition, "the additional properties that additionalProperties allows next to its own")
        }
        return ObjectShape(
            properties = definition.properties,
            required = definition.required.toSet(),
            dependencies = definition.dependentRequired,
            known = definition.properties.keys.takeIf { isClosed },
        )
    }

    private fun isOpen(definition: SchemaDefinition): Boolean {
        val others = definition.additionalProperties
        return others != null && SchemaKeywords.acceptsAll(others) && SchemaKinds.isComposable(definition)
    }

    fun member(schema: Schema): ObjectShape {
        val member = resolved(schema)
        val isObject = member != null && SchemaKinds.isObject(member)
        val isLoose = member != null && (SchemaKinds.isUnconstrained(member) || SchemaKinds.isLimit(member))
        if (member == null || !(isObject || isLoose)) {
            return refused(schema, "allOf with a member that is no object of this document")
        }
        SchemaSupport.audit(scope, member)
        SchemaSupport.report(scope, member, checked = SchemaKeywords.objects)
        return shapeOf(member)
    }

    fun resolved(schema: Schema): SchemaDefinition? {
        val targets = generateSequence(schema as? SchemaDefinition, ::target)
        val chain = targets.take(MOST_REFERENCES).toList()
        chain.dropLast(1).forEach { hop -> SchemaSupport.report(scope, hop, checked = setOf(REFERENCE)) }
        return chain.lastOrNull()?.takeIf { last -> last.reference == null || SchemaKinds.isNarrowed(last) }
    }

    private fun target(definition: SchemaDefinition): SchemaDefinition? {
        val reference = definition.reference?.takeUnless { SchemaKinds.isNarrowed(definition) }
        reference?.let(scope::auditReference)
        return reference?.let(scope::componentOf) as? SchemaDefinition
    }

    private fun merged(owner: SchemaDefinition, first: ObjectShape, second: ObjectShape): ObjectShape {
        if (!isAffordable(owner, second)) return empty
        val clashing = second.properties.filter { [name, schema] -> first.properties[name]?.equals(schema) == false }
        clashing.keys.forEach { name -> refused(owner, "allOf that declares the property ${shown(name)} in two ways") }
        return ObjectShape(
            properties = first.properties + second.properties,
            required = first.required + second.required,
            dependencies = dependencies(first, second),
            known = known(listOfNotNull(first.known, second.known)),
        )
    }

    private fun isAffordable(owner: SchemaDefinition, inherited: ObjectShape): Boolean {
        val isExhaustedBefore = budget.isExhausted
        budget.spend(inherited)
        val isExhausted = budget.isExhausted
        if (isExhausted && !isExhaustedBefore) scope.unsupported(owner, EXCESS)
        return !isExhausted
    }

    private fun dependencies(first: ObjectShape, second: ObjectShape): Map<String, List<String>> {
        val triggers = first.dependencies.keys + second.dependencies.keys
        return triggers.associateWith { trigger ->
            val names = first.dependencies[trigger].orEmpty() + second.dependencies[trigger].orEmpty()
            names.distinct()
        }
    }

    private fun known(names: List<Set<String>>): Set<String>? =
        names.reduceOrNull { kept, more -> kept.intersect(more) }

    private fun refused(schema: Schema, what: String): ObjectShape {
        scope.unsupported(schema, what)
        return empty
    }
}
