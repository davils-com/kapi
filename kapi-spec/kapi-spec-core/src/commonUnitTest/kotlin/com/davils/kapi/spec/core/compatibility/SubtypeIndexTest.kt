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

package com.davils.kapi.spec.core.compatibility

import com.davils.kapi.spec.core.policy.WorkExhaustedException
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val PET: String = "Pet"

private const val CAT: String = "Cat"

private const val KITTEN: String = "Kitten"

private const val DOG: String = "Dog"

private fun named(name: String, configure: FakeSchema.() -> Unit = {}): FakeSchema = schema {
    location = at("/components/schemas/$name")
    configure()
}

private fun extending(name: String, base: SchemaView): FakeSchema =
    named(name) { allOf = listOf(schema { target = base }, schema()) }

private fun indexOf(vararg components: Pair<String, SchemaView>, maximumSteps: Long = 100L): SubtypeIndex {
    val settings = ComparisonBuilder()
    settings.limits { maximumNodes = maximumSteps }
    return SubtypeIndex(mapOf(*components), ChangeLog("test", settings.build()))
}

class SubtypeIndexTest : FunSpec({
    context("the subtypes of a schema with a discriminator") {
        test("are the components that extend it, also through another one") {
            val pet = named(PET)
            val cat = extending(CAT, pet)
            val kitten = extending(KITTEN, cat)
            val index = indexOf(PET to pet, CAT to cat, KITTEN to kitten, DOG to named(DOG))

            index.of(pet, emptyMap()) shouldBe mapOf(CAT to cat, KITTEN to kitten)
            index.of(cat, emptyMap()) shouldBe mapOf(KITTEN to kitten)
        }

        test("are the components it lists as alternatives") {
            val cat = named(CAT)
            val dog = named(DOG)
            val pet = named(PET) {
                oneOf = listOf(schema { target = cat }, schema())
                anyOf = listOf(schema { target = dog })
            }

            indexOf(PET to pet, CAT to cat, DOG to dog).of(pet, emptyMap()) shouldBe mapOf(CAT to cat, DOG to dog)
        }

        test("take the names the discriminator maps and are not named again") {
            val pet = named(PET)
            val cat = extending(CAT, pet)
            val dog = extending(DOG, pet)
            val index = indexOf(PET to pet, CAT to cat, DOG to dog)

            index.of(pet, mapOf("meow" to cat)) shouldBe mapOf("meow" to cat, DOG to dog)
            index.of(pet, mapOf(DOG to cat)) shouldBe mapOf(DOG to cat)
        }

        test("end when the components extend each other") {
            val pet = named(PET)
            val cat = extending(CAT, pet)
            pet.allOf = listOf(schema { target = cat })

            indexOf(PET to pet, CAT to cat).of(pet, emptyMap()) shouldBe mapOf(CAT to cat, PET to pet)
        }

        test("leave out what has no place in a document") {
            val nowhere = schema()
            val cat = extending(CAT, nowhere)
            val pet = named(PET) { oneOf = listOf(schema { target = nowhere }) }
            val index = indexOf(PET to pet, DOG to nowhere, CAT to cat)

            index.of(pet, emptyMap()).shouldBeEmpty()
            index.of(nowhere, emptyMap()).shouldBeEmpty()
        }

        test("count against the steps of the comparison") {
            val pet = named(PET)
            val index = indexOf(PET to pet, CAT to extending(CAT, pet), maximumSteps = 2L)

            shouldThrow<WorkExhaustedException> { index.of(pet, emptyMap()) }
        }
    }
})
