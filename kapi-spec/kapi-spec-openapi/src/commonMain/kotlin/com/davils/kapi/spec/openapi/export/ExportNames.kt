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

package com.davils.kapi.spec.openapi.export

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.bundle.ComponentCatalogue
import com.davils.kapi.spec.openapi.bundle.ComponentName
import com.davils.kapi.spec.openapi.bundle.MappedTargets
import com.davils.kapi.spec.openapi.bundle.SchemaFamilies
import com.davils.kapi.spec.openapi.model.schema.Discriminator
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement

private const val DEFINITIONS: String = $$"#/$defs/"

internal class ExportNames(private val document: Document) {
    private val catalogue: ComponentCatalogue = ComponentCatalogue(document)
    private val families: SchemaFamilies = SchemaFamilies(catalogue)
    private val mapped: MappedTargets = MappedTargets(document, catalogue.place)
    private val requested: MutableSet<Definition> = mutableSetOf()
    private val pending: ArrayDeque<Definition> = ArrayDeque()
    private var uses: OrderedSet<String> = OrderedSet()
    private val refusals: MutableSet<ExportRefusal> = mutableSetOf()

    fun next(): Definition? = pending.removeFirstOrNull()

    fun exported(write: () -> JsonElement): Exported {
        uses = OrderedSet()
        refusals.clear()
        return Exported(content = write(), uses = uses.toList(), refusals = refusals.toList())
    }

    fun schemaOf(name: ComponentName): Schema? = catalogue.schemaOf(name)

    fun referenceIn(schema: Schema): Reference? = when (schema) {
        is FixedSchema -> null
        is SchemaDefinition -> schema.reference
    }

    fun referenceOf(schema: SchemaDefinition, place: Place): String? =
        schema.reference?.let { reference -> textOf(reference, place) }

    private fun textOf(reference: Reference, place: Place): String {
        val name = nameOf(reference.target)
        if (name != null) return referenceTo(definitionOf(name, place))
        refuse("The reference ${SafeText.quoted(reference.text)} leads to no schema", reference.location)
        return reference.text
    }

    private fun definitionOf(name: ComponentName, place: Place): Definition {
        val isWhole = !place.isPart && place.use != SchemaUse.Patch
        val isFamily = isWhole && families.descendantsOf(name).isNotEmpty()
        return Definition(name = name, use = place.use, isFamily = isFamily)
    }

    fun membersOf(name: ComponentName, discriminator: Discriminator, base: SchemaDefinition): List<ComponentName> {
        val own = name.takeIf { isMember(name, discriminator, base) }
        return listOfNotNull(own) + families.descendantsOf(name)
    }

    fun referenceTo(definition: Definition): String {
        uses.add(definition.key)
        if (requested.add(definition)) pending.add(definition)
        return DEFINITIONS + definition.key
    }

    fun nameOf(target: Target): ComponentName? {
        val schema = document.targets[target] as? Schema
        return catalogue.nameOf(target)?.takeIf { name -> name.kind == ReferenceKind.Schema }
            ?: schema?.let { found -> catalogue.hoisted(target, found) }
    }

    fun tagsOf(schema: SchemaDefinition, discriminator: Discriminator, member: ComponentName): List<String> {
        val names = discriminator.mapping.mapValues { [_, text] -> mappedName(schema, text) }
        names.filterValues { name -> name == null }.keys.forEach { tag ->
            refuse("The discriminator maps ${SafeText.quoted(tag)} to no schema", schema.location)
        }
        val declared = names.filterValues { name -> name?.key == member.key }.keys.toList()
        return declared + listOf(member.name).filter { name -> name !in names }
    }

    fun refuseDynamic(schema: SchemaDefinition) {
        val text = schema.dynamicReference ?: return
        refuse("The schema holds the dynamic reference ${SafeText.quoted(text)}", schema.location)
    }

    private fun refuse(message: String, location: Location?) {
        refusals.add(ExportRefusal(message, location))
    }

    private fun mappedName(schema: SchemaDefinition, text: String): ComponentName? =
        catalogue.nameOf(ReferenceKind.Schema, text) ?: mapped.of(schema, text)?.let(::nameOf)

    private fun isMember(name: ComponentName, discriminator: Discriminator, base: SchemaDefinition): Boolean {
        val tag = base.properties[discriminator.propertyName] as? SchemaDefinition
        val target = tag?.reference?.let { reference -> document.targets[reference.target] } as? SchemaDefinition
        val values = (target ?: tag)?.enumeration ?: return true
        val tags = tagsOf(base, discriminator, name)
        return values.any { value -> (value as? Value.Text)?.value in tags }
    }
}
