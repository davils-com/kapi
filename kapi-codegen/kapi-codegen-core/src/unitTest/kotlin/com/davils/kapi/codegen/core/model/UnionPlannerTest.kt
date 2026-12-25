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
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.kotlinOf
import com.davils.kapi.codegen.core.fixture.kotlinTextOf
import com.davils.kapi.codegen.core.fixture.partialOf
import com.davils.kapi.codegen.core.fixture.readWith
import com.davils.kapi.codegen.core.fixture.refusedOf
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.textOf
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val CAT: String = "Cat: {type: object, required: [kind], properties: {kind: {type: string}}}"

private const val DOG: String = "Dog: {type: object, required: [kind], properties: {kind: {type: string}}}"

private const val MEMBERS: String = $$"[{$ref: '#/components/schemas/Cat'}, {$ref: '#/components/schemas/Dog'}]"

private const val ANIMAL: String = "Animal: {oneOf: $MEMBERS, discriminator: {propertyName: kind}}"

private const val TAG: String = "discriminator: {propertyName: kind}"

private const val ALL: String = "All: {type: object, required: [since], properties: {since: {type: string}}}"

private const val ONE: String = "One: {type: object, required: [id], properties: {id: {type: string}}}"

private const val WATCHES: String = $$"[{$ref: '#/components/schemas/All'}, {$ref: '#/components/schemas/One'}]"

private const val UNION: String = "PetstoreAnimal"

private const val SERIALIZER: String = "PetstoreAnimalSerializer"

private const val CAT_ENTRY: String = """"cat" to PetstoreCat.serializer(),"""

private const val EXTENDING: String = $$"Child: {allOf: [{$ref: '#/components/schemas/Base'}]}"

private val uri: DocumentUri = DocumentUri("file:///specs/petstore.yaml")

private fun tagged(tag: String): String = "Base: {type: object, required: [kind], properties: {$tag}, $TAG}"

private const val KIND: String = $$"kind: {$ref: '#/components/schemas/Kind'}"

private val named: Map<String, List<String>> = mapOf(
    "" to emptyList(),
    "kind: true" to emptyList(),
    KIND to listOf("Kind: {type: string, enum: [Base, Child]}"),
)

private val unnamed: Map<String, List<String>> = mapOf(
    "kind: {type: integer, enum: [1, 2]}" to emptyList(),
    KIND to listOf("Kind: {type: string, enum: [Child]}"),
)

private suspend fun message(lines: List<String>): String = refusedOf(schemas(lines)).diagnostics.first().message

class UnionPlannerTest : FunSpec({
    context("a union with a discriminator") {
        test("is a sealed interface that its members implement") {
            val lines = listOf(ANIMAL, CAT, DOG)

            kotlinOf(lines, UNION) shouldContain "@Serializable(with = PetstoreAnimalSerializer::class)"
            kotlinOf(lines, UNION) shouldContain
                "public sealed interface PetstoreAnimal : Validatable"
            kotlinOf(lines, "PetstoreCat") shouldContain "    PetstoreAnimal {"
            kotlinOf(lines, "PetstoreDog") shouldContain "    PetstoreAnimal {"
        }

        test("reads the member the discriminator names, by the name of its schema when nothing maps it") {
            val kotlin = kotlinOf(listOf(ANIMAL, CAT, DOG), SERIALIZER)

            kotlin shouldContain "internal object PetstoreAnimalSerializer : UnionSerializer"
            kotlin shouldContain """"Cat" to PetstoreCat.serializer(),"""
            kotlin shouldContain """"Dog" to PetstoreDog.serializer(),"""
            kotlin shouldContain """val tag = fields?.get("kind") as? JsonPrimitive"""
            kotlin shouldContain """throw SerializationException("The property kind names none of Cat, Dog")"""
        }

        test("reads a member under every value that is mapped to it") {
            val mapping = "mapping: {cat: '#/components/schemas/Cat', kitten: Cat}"
            val animal = "Animal: {anyOf: $MEMBERS, discriminator: {propertyName: kind, $mapping}}"
            val kotlin = kotlinOf(listOf(animal, CAT, DOG), SERIALIZER)

            kotlin shouldContain CAT_ENTRY
            kotlin shouldContain """"kitten" to PetstoreCat.serializer(),"""
            kotlin shouldContain """"Dog" to PetstoreDog.serializer(),"""
        }

        test("is refused when the mapping leads elsewhere, whatever its last segment says") {
            val foreign = mapOf(DocumentUri("file:/work/specs/other.yaml") to "{Cat: {type: object}}\n")
            val discriminator = "discriminator: {propertyName: kind, mapping: {cat: 'other.yaml#/Cat'}}"
            val lines = schemas(listOf("Animal: {anyOf: $MEMBERS, $discriminator}", CAT, DOG))
            val dead = lines.map { line -> line.replace(oldValue = "other.yaml#/Cat", newValue = "#/nowhere/Dog") }

            val documents = listOf(readWith(foreign, lines).document, partialOf(dead))

            documents.forEach { document ->
                val generation = generator().generate(document, emptyList())
                val refused = generation.shouldBeInstanceOf<Generation.Refused>()

                refused.diagnostics.first().message shouldContain """a discriminator that maps "cat" to no member"""
            }
        }

        test("reads the member a mapping leads to by the name of the file") {
            val mapping = "mapping: {cat: 'petstore.yaml#/components/schemas/Cat'}"
            val animal = "Animal: {anyOf: $MEMBERS, discriminator: {propertyName: kind, $mapping}}"

            kotlinOf(listOf(animal, CAT, DOG), SERIALIZER) shouldContain CAT_ENTRY
        }

        test("reads the member a mapping leads to from the address the document gives itself") {
            val own = "cat: 'pets.yaml#/components/schemas/Cat', dog: '#/components/schemas/Dog'"
            val animal = "Animal: {oneOf: $MEMBERS, discriminator: {propertyName: kind, mapping: {$own}}}"
            val text = textOf(schemas(listOf(animal, CAT, DOG)))
            val addressed = text.replace(
                oldValue = "openapi: 3.1.0",
                newValue = $$"openapi: 3.2.0\n$self: https://example.com/api/pets.yaml",
            )
            val reading = OpenApi.reader().read(Source.Text(addressed, uri))
            val read = reading.shouldBeInstanceOf<Reading.Read>()
            val outcome = generator().generate(read.document)
            val generation = outcome.shouldBeInstanceOf<Generation.Generated>()
            val kotlin = kotlinTextOf(generation)

            generation.diagnostics.shouldBeEmpty()
            kotlin shouldContain CAT_ENTRY
            kotlin shouldContain """"dog" to PetstoreDog.serializer(),"""
        }

        listOf("other.yaml#/components/schemas/Cat", "#", "#/components/schemas/Bird", "http://[").forEach { target ->
            test("is refused when the mapping leads to no schema of the document: $target") {
                val mapping = "mapping: {cat: '$target'}"
                val animal = "Animal: {oneOf: $MEMBERS, discriminator: {propertyName: kind, $mapping}}"
                val reading = OpenApi.reader().read(Source.Text(textOf(schemas(listOf(animal, CAT, DOG))), uri))
                val read = reading as? Reading.Read
                val document = read?.document ?: reading.shouldBeInstanceOf<Reading.Invalid>().partial
                val found = generator().generate(document).diagnostics

                found.single().message shouldContain """a discriminator that maps "cat" to no member"""
            }
        }

        test("is validated as the member it is where a property holds it") {
            val owner = $$"Owner: {type: object, properties: {pet: {$ref: '#/components/schemas/Animal'}}}"
            val kotlin = kotlinOf(listOf(ANIMAL, CAT, DOG, owner), "PetstoreOwner")

            kotlin shouldContain "public val pet: PetstoreAnimal? = null"
            kotlin shouldContain "within(::pet) { with(pet) { validate() } }"
        }

        test("is declared where a property holds it inline as well") {
            val pet = "{oneOf: $MEMBERS, discriminator: {propertyName: kind}}"
            val owner = "Owner: {type: object, properties: {pet: $pet}}"
            val kotlin = kotlinOf(listOf(owner, CAT, DOG), "PetstoreOwnerPet")

            kotlin shouldContain "public sealed interface PetstoreOwnerPet"
        }
    }

    context("a schema with a discriminator that others extend") {
        test("is the sealed interface of the schemas that are all of it") {
            val shape = "Shape: {type: object, required: [kind], properties: {kind: {type: string}}, $TAG}"
            val base = $$"{$ref: '#/components/schemas/Shape'}"
            val circle = "Circle: {allOf: [$base], properties: {radius: {type: integer}}}"
            val loose = "Loose: {allOf: [{type: object, properties: {a: {type: string}}}]}"
            val lines = listOf(shape, circle, "Anything: true", loose)

            kotlinOf(lines, "PetstoreShape") shouldContain "public sealed interface PetstoreShape"
            kotlinOf(lines, "PetstoreShapeSerializer") shouldContain
                """"Circle" to PetstoreCircle.serializer(),"""
            kotlinOf(lines, "PetstoreCircle") shouldContain "public val kind: String,"
            kotlinOf(lines, "PetstoreCircle") shouldContain "    PetstoreShape {"
        }
    }

    context("a union of the schemas that extend another") {
        val base = "Base: {type: object, required: [kind], properties: {kind: {type: string}}, $TAG}"

        test("has the schemas that extend it through others, and reports the base it leaves out") {
            val child = EXTENDING
            val grandchild = $$"Grandchild: {allOf: [{$ref: '#/components/schemas/Child'}]}"
            val lines = listOf(base, child, grandchild)
            val generation = generationOf(schemas(lines))

            kotlinOf(lines, "PetstoreBaseSerializer") shouldContain
                """"Grandchild" to PetstoreGrandchild.serializer(),"""
            generation.codes() shouldBe listOf(CodegenCodes.SCHEMA_OMITTED)
            generation.diagnostics.single().message shouldContain "the schema \"Base\" itself"
        }

        test("reports no base that the values of the discriminator leave out") {
            val closed = base.replace(oldValue = "{type: string}", newValue = "{type: string, enum: [Child]}")
            val child = EXTENDING

            generationOf(schemas(listOf(closed, child))).codes() shouldBe emptyList()
        }
    }

    context("the tag of a schema that others extend") {
        val child = EXTENDING

        named.forEach { [tag, declared] ->
            test("may name the schema itself, which is then reported as left out: $tag") {
                val generation = generationOf(schemas(listOf(tagged(tag), child) + declared))

                generation.codes().first() shouldBe CodegenCodes.SCHEMA_OMITTED
            }
        }

        unnamed.forEach { [tag, declared] ->
            test("never names the schema itself, which nothing is reported for: $tag") {
                val generation = generationOf(schemas(listOf(tagged(tag), child) + declared))

                generation.codes().shouldBeEmpty()
            }
        }

        test("is refused on a schema written inline, which nothing can extend") {
            val inline = "{type: object, required: [kind], properties: {kind: {type: string}}, $TAG}"

            message(listOf("Owner: {type: object, properties: {pet: $inline}}")) shouldContain
                "a discriminator on a schema that nothing extends or chooses from"
        }
    }

    context("a union without a discriminator") {
        test("reads the member whose own required property the object has, and exactly one for oneOf") {
            val kotlin = kotlinOf(listOf("Command: {oneOf: $WATCHES}", ALL, ONE), "PetstoreCommandSerializer")

            kotlin shouldContain """"since" to PetstoreAll.serializer(),"""
            kotlin shouldContain """"id" to PetstoreOne.serializer(),"""
            kotlin shouldContain "val present = members.keys.filter { name -> fields?.containsKey(name) == true }"
            kotlin shouldContain "val key = present.singleOrNull().orEmpty()"
            kotlin shouldContain """throw SerializationException("The object has not exactly one of since, id")"""
        }

        test("reads the first member that fits for anyOf") {
            val kotlin = kotlinOf(listOf("Command: {anyOf: $WATCHES}", ALL, ONE), "PetstoreCommandSerializer")

            kotlin shouldContain "val key = present.firstOrNull().orEmpty()"
            kotlin shouldContain """throw SerializationException("The object has none of since, id")"""
        }

        test("is refused when a member has no required property the others lack") {
            val twin = "One: {type: object, required: [since], properties: {since: {type: string}}}"

            message(listOf("Command: {oneOf: $WATCHES}", ALL, twin)) shouldContain
                "a union whose member \"All\" has no required property the others lack"
        }
    }

    context("a union the generator cannot write") {
        test("has a member that is no object in the components") {
            val problem = "a union with a member that is no object in the components"
            val inline = "[{type: object, properties: {kind: {type: string}}}]"

            message(listOf("Animal: {oneOf: $inline, $TAG}")) shouldContain problem
            message(listOf("Animal: {oneOf: [true], $TAG}")) shouldContain problem
            val anything = $$"[{$ref: '#/components/schemas/Anything'}]"

            message(listOf("Animal: {oneOf: $anything, $TAG}", "Anything: true")) shouldContain problem
            val text = $$"[{$ref: '#/components/schemas/Text'}]"

            message(listOf("Animal: {oneOf: $text, $TAG}", "Text: {type: string}")) shouldContain problem
        }

        test("has a member that does not require the discriminator") {
            val loose = "Dog: {type: object, properties: {kind: {type: string}}}"

            message(listOf(ANIMAL, CAT, loose)) shouldContain """a union whose member "Dog" does not require "kind""""
        }

        test("maps a value to what is no member") {
            val animal = "Animal: {oneOf: $MEMBERS, discriminator: {propertyName: kind, mapping: {bird: Bird}}}"
            val bird = "Bird: {type: object, required: [kind], properties: {kind: {type: string}}}"

            message(listOf(animal, CAT, DOG, bird)) shouldContain "a discriminator that maps \"bird\" to no member"
        }
    }
})
