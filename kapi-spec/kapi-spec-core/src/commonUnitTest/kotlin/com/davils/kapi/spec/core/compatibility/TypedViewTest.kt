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

import com.davils.kapi.spec.core.value.Value
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val STRING: String = "string"

private const val INTEGER: String = "integer"

private const val ARRAY: String = "array"

private const val OBJECT: String = "object"

private const val NULL: String = "null"

private const val FORMAT: String = "format"

private const val NAME: String = "name"

private val origin: FakeSchema = schema {
    location = at("/components/schemas/Any")
    types = setOf(STRING, INTEGER, ARRAY, OBJECT)
    format = "date"
    pattern = "^a"
    minLength = number(1L)
    maxLength = number(2L)
    minimum = number(1L)
    isMinimumExclusive = true
    maximum = number(2L)
    isMaximumExclusive = true
    multipleOf = number(1L)
    minItems = number(1L)
    maxItems = number(2L)
    hasUniqueItems = true
    items = schema()
    minProperties = number(1L)
    maxProperties = number(2L)
    properties = mapOf(NAME to schema())
    required = listOf(NAME)
    additionalProperties = schema()
    discriminator = NAME
    subtypes = mapOf(NAME to schema())
    dependentRequired = mapOf(NAME to listOf(OBJECT))
    isDeprecated = true
    isReadOnly = true
    isWriteOnly = true
}

private fun partOf(view: SchemaView, type: String): SchemaView =
    TypedView.partsOf(view).first { part -> part.types == setOf(type) }

private fun keywordsOf(view: SchemaView): Set<String> {
    val values = mapOf(
        FORMAT to view.format,
        "pattern" to view.pattern,
        "minLength" to view.minLength,
        "maxLength" to view.maxLength,
        "minimum" to view.minimum,
        "exclusiveMinimum" to view.isMinimumExclusive.takeIf { isExclusive -> isExclusive },
        "maximum" to view.maximum,
        "exclusiveMaximum" to view.isMaximumExclusive.takeIf { isExclusive -> isExclusive },
        "multipleOf" to view.multipleOf,
        "minItems" to view.minItems,
        "maxItems" to view.maxItems,
        "uniqueItems" to view.hasUniqueItems.takeIf { isUnique -> isUnique },
        "items" to view.items,
        "minProperties" to view.minProperties,
        "maxProperties" to view.maxProperties,
        "properties" to view.properties.keys.firstOrNull(),
        "required" to view.required.firstOrNull(),
        "additionalProperties" to view.additionalProperties,
        "discriminator" to view.discriminator,
        "subtypes" to view.subtypes.keys.firstOrNull(),
        "dependentRequired" to view.dependentRequired.keys.firstOrNull(),
    )
    return values.filterValues { value -> value != null }.keys
}

class TypedViewTest : FunSpec({
    context("the part of a schema for one of its types") {
        test("keeps only the keywords that restrict the type") {
            keywordsOf(partOf(origin, STRING)) shouldBe setOf(FORMAT, "pattern", "minLength", "maxLength")
            keywordsOf(partOf(origin, INTEGER)) shouldBe
                setOf(FORMAT, "minimum", "exclusiveMinimum", "maximum", "exclusiveMaximum", "multipleOf")
            keywordsOf(partOf(origin, ARRAY)) shouldBe setOf("minItems", "maxItems", "uniqueItems", "items")
            keywordsOf(partOf(origin, OBJECT)) shouldBe setOf(
                "minProperties",
                "maxProperties",
                "properties",
                "required",
                "additionalProperties",
                "discriminator",
                "subtypes",
                "dependentRequired",
            )
        }

        test("adds no keyword the schema does not have") {
            val free = schema { types = setOf(INTEGER, ARRAY, OBJECT) }

            val keywords = TypedView.partsOf(free).flatMap(::keywordsOf)
            keywords.shouldBeEmpty()
        }

        test("stands where the schema stands and shares what holds for every type") {
            val part = partOf(origin, STRING)

            part.location shouldBe origin.location
            listOf(part.isDeprecated, part.isReadOnly, part.isWriteOnly) shouldBe listOf(true, true, true)
        }

        test("restricts null by an enum only when the enum leaves null out") {
            val nullable = schema {
                types = setOf(STRING, NULL)
                enumeration = listOf(Value.Text(NAME), Value.Null())
            }
            val named = schema {
                types = setOf(STRING, NULL)
                enumeration = listOf(Value.Text(NAME))
            }

            partOf(nullable, NULL).enumeration shouldBe null
            partOf(nullable, STRING).enumeration shouldBe nullable.enumeration
            partOf(named, NULL).enumeration shouldBe named.enumeration
        }

        test("is the schema itself when it has at most one type") {
            val single = schema { types = setOf(STRING) }

            TypedView.partsOf(single) shouldBe listOf(single)
            TypedView.partsOf(schema()).single().types shouldBe null
        }
    }
})
