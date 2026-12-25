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

package com.davils.kapi.spec.core.diagnostic

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class PlaceTest : FunSpec({
    val first = DocumentUri("memory:/first.yaml")
    val second = DocumentUri("memory:/second.yaml")

    context("a place") {
        test("leads to the pointer it was made of") {
            val pointer = JsonPointer.of("paths", "/pets/{id}", "get")

            Place.of(pointer).pointer shouldBe pointer
            Place.ROOT.pointer shouldBe JsonPointer.ROOT
        }

        test("equals another one with the same tokens and differs in every token") {
            val place = Place.ROOT.child("a").child("b")

            place shouldBe Place.of(JsonPointer.of("a", "b"))
            place.hashCode() shouldBe Place.of(JsonPointer.of("a", "b")).hashCode()
            place shouldNotBe Place.of(JsonPointer.of("b", "a"))
            place shouldNotBe Place.of(JsonPointer.of("b"))
            place.equals("/a/b") shouldBe false
            place.toString() shouldBe "/a/b"
        }

        test("sorts after every place above it") {
            Place.ROOT.child("a") shouldBeGreaterThan Place.ROOT
        }
    }

    context("the key of a place") {
        test("tells the same place of two documents apart") {
            val key = PlaceKey(first, Place.ROOT)

            key shouldBe PlaceKey(first, Place.ROOT)
            key.hashCode() shouldBe PlaceKey(first, Place.ROOT).hashCode()
            key shouldNotBe PlaceKey(second, Place.ROOT)
            key shouldNotBe PlaceKey(first, Place.ROOT.child("a"))
            PlaceKey(first, Place.ROOT.child("a")).toString() shouldBe "memory:/first.yaml#/a"
            key.equals("memory:/first.yaml#") shouldBe false
        }
    }
})
