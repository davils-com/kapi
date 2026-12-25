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

package com.davils.kapi.spec.core.model

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.model.fixture.Node
import com.davils.kapi.spec.core.model.fixture.node
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.core.policy.WorkExhaustedException
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

private const val PET: String = "pet"

private const val TOY: String = "toy"

private const val ROOT: String = "root"

private const val STEPS: Long = 100L

private val document: DocumentUri = DocumentUri("memory:/api.yaml")

private fun placed(name: String, vararg items: Node, place: String = name): Node = node(name) {
    location = Location(document, JsonPointer.of(place))
    this.items += items
}

private fun namesOf(elements: List<Element>): List<String> =
    elements.filterIsInstance<Node>().map { element -> element.name }

class ElementIndexTest : FunSpec({
    context("an index of elements") {
        test("knows an element by its document and place and keeps the first of a place") {
            val index = ElementIndex(WorkBudget(STEPS))
            val pet = placed(PET)

            index.add(pet) shouldBe true
            index.add(placed(TOY, place = PET)) shouldBe false

            val place = Place.ROOT.child(PET)
            index.find(document, place) shouldBeSameInstanceAs pet
            index.find(document, Place.ROOT) shouldBe null
            index.find(DocumentUri("memory:/other.yaml"), place) shouldBe null
        }

        test("never knows an element without a location") {
            val index = ElementIndex(WorkBudget(STEPS))
            val pet = node(PET)

            index.add(pet) shouldBe true
            index.add(pet) shouldBe true
        }

        test("spends a step for every element") {
            val index = ElementIndex(WorkBudget(allowed = 1L))
            index.add(placed(PET))

            shouldThrow<WorkExhaustedException> { index.add(placed(TOY)) }
        }
    }

    context("the distinct elements below a root") {
        test("are every element of a new place, depth first and in the order of the fields") {
            val index = ElementIndex(WorkBudget(STEPS))
            val root = placed(ROOT, placed(PET, placed(TOY)), node("built"), placed("last"))

            namesOf(index.distinct(root)) shouldBe listOf(ROOT, PET, TOY, "built", "last")
        }

        test("leave out a place that was read again but not what stands only below it") {
            val index = ElementIndex(WorkBudget(STEPS))
            val again = placed("again", placed(TOY), place = PET)
            val root = placed(ROOT, placed(PET), again)

            namesOf(index.distinct(root)) shouldBe listOf(ROOT, PET, TOY)
        }

        test("are visited once, however often an element is held") {
            val index = ElementIndex(WorkBudget(allowed = 5L))
            val pet = placed(PET, placed(TOY))
            val root = placed(ROOT, pet, pet)

            namesOf(index.distinct(root)) shouldBe listOf(ROOT, PET, TOY)
            index.distinct(root) shouldBe emptyList()
        }
    }
})
