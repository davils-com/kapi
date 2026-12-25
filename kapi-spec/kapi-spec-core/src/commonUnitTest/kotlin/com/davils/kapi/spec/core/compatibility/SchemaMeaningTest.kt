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

import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val STRING: String = "string"

private const val INTEGER: String = "integer"

private const val OBJECT: String = "object"

private const val NULL: String = "null"

private const val ID: String = "id"

private const val CAT: String = "cat"

private const val ANY_OF: String = "any-of"

private const val ONE_OF: String = "one-of"

private const val ALL_OF: String = "all-of"

private const val DISCRIMINATOR: String = "discriminator"

private const val INCOMPLETE: String = "incomplete"

private const val PROPERTY_REMOVED: String = "property-removed"

private const val PROPERTY_ADDED: String = "property-added"

private const val PROPERTY_OPTIONAL: String = "property-optional"

private const val ACCEPTS: String = "accepts"

private const val DEPENDENT_REQUIRED: String = "dependent-required"

private const val LONG_NAME: Int = 400

private fun typed(vararg names: String): FakeSchema = schema { types = names.toSet() }

private fun needing(name: String): FakeSchema = schema {
    types = setOf(OBJECT)
    properties = mapOf(name to typed(STRING))
    required = listOf(name)
}

private fun closed(vararg names: String): FakeSchema = schema {
    properties = names.associateWith { typed(STRING) }
    additionalProperties = schema { isAccepting = false }
}

private fun conditioned(type: String): FakeSchema = schema { conditions = mapOf("not" to typed(type)) }

private fun told(value: String, type: String): FakeSchema = schema {
    discriminator = "kind"
    subtypes = mapOf(value to schema { properties = mapOf("lives" to typed(type)) })
}

private fun placed(name: String, type: String): FakeSchema = schema {
    location = at("/${"x".repeat(LONG_NAME)}/$name")
    types = setOf(type)
}

private fun Pair<SchemaView, SchemaView>.outcome(
    direction: Direction = Direction.Request,
): List<Pair<String, Pair<Impact, Impact>>> {
    val comparison = compared(direction)
    return comparison.rules().zip(comparison.impacts())
}

internal class SchemaMeaningTest : FunSpec({
    context("a schema that becomes a choice") {
        val alternatives = listOf(needing("email"), needing("phone"))

        test("is narrowed when the choice accepts less") {
            val free = typed(OBJECT)
            val choice = schema { oneOf = alternatives }

            (free to choice).outcome() shouldBe listOf(ONE_OF to narrowedInRequest)
            (choice to free).outcome() shouldBe listOf(ONE_OF to widenedInRequest)
            (choice to free).outcome(Direction.Response) shouldBe listOf(ONE_OF to narrowedInRequest)
            (free to choice).outcome(Direction.Response) shouldBe listOf(ONE_OF to widenedInRequest)
        }

        test("is narrowed when a free object gets described fields") {
            val described = schema {
                types = setOf(OBJECT)
                properties = mapOf(ID to typed(STRING))
            }
            val choice = schema { oneOf = listOf(described) }
            val wider = schema { oneOf = listOf(described, typed(NULL)) }

            (typed(OBJECT) to choice).outcome() shouldBe listOf(ONE_OF to narrowedInRequest)
            (choice to typed(OBJECT)).outcome() shouldBe listOf(ONE_OF to widenedInRequest)
            (described to wider).outcome() shouldBe listOf(ONE_OF to widenedInRequest)
        }

        test("is widened when the choice accepts more") {
            val choice = schema { anyOf = listOf(typed(STRING), typed(INTEGER)) }

            (typed(STRING) to choice).outcome() shouldBe listOf(ANY_OF to widenedInRequest)
            (choice to typed(STRING)).outcome() shouldBe listOf(ANY_OF to narrowedInRequest)
        }

        test("breaks both sides when the choice accepts something else") {
            val choice = schema { anyOf = listOf(typed(INTEGER), typed("boolean")) }

            (typed(STRING) to choice).outcome() shouldBe listOf(ANY_OF to breaksBoth)
        }

        test("is the same when the choice only names its types one by one") {
            val both = typed(STRING, NULL)
            val any = schema { anyOf = listOf(typed(STRING), typed(NULL)) }
            val one = schema { oneOf = listOf(typed(NULL), typed(STRING)) }

            (both to any).compared().changes.shouldBeEmpty()
            (any to both).compared().changes.shouldBeEmpty()
            (both to one).compared().changes.shouldBeEmpty()
        }

        test("is narrowed when rules stand beside the choice") {
            val before = needing(ID)
            val after = needing(ID)
            after.oneOf = alternatives

            (before to after).outcome() shouldBe listOf(ONE_OF to narrowedInRequest)
            (after to before).outcome() shouldBe listOf(ONE_OF to widenedInRequest)
        }

        test("is judged by its keyword when the alternatives stay the same") {
            val schemas = listOf(typed(STRING), typed(INTEGER))
            val any = schema { anyOf = schemas }
            val one = schema { oneOf = schemas }

            (any to one).outcome() shouldBe listOf(ONE_OF to narrowedInRequest)
            (one to any).outcome() shouldBe listOf(ANY_OF to widenedInRequest)
        }

        test("is widened when an alternative no longer needs a property") {
            val described = schema {
                types = setOf(OBJECT)
                properties = mapOf("name" to typed(STRING))
            }

            (needing(ID) to schema { oneOf = listOf(described) }).outcome() shouldBe listOf(ONE_OF to widenedInRequest)
        }

        test("is incomplete when an alternative or a property of one leads nowhere") {
            val lost = schema { isUnresolved = true }
            val choice = schema { anyOf = listOf(typed(STRING), lost) }
            val inner = schema {
                types = setOf(OBJECT)
                properties = mapOf(ID to lost)
            }

            (typed(STRING) to choice).outcome() shouldBe listOf(INCOMPLETE to breaksBoth)
            (needing(ID) to schema { oneOf = listOf(inner) }).compared().rules() shouldBe listOf(INCOMPLETE, ONE_OF)
        }

        test("is incomplete when the steps run out within the choice") {
            val choice = schema { anyOf = listOf(typed(STRING), typed(NULL)) }

            val comparison = (typed(STRING) to choice).compared { limits { maximumNodes = 1L } }

            comparison.rules() shouldBe listOf(INCOMPLETE, ANY_OF)
            comparison.impacts() shouldBe listOf(breaksBoth, breaksBoth)
        }

        test("ends when the choice leads back to it") {
            val before = typed(OBJECT)
            before.location = at("/before")
            before.properties = mapOf("next" to schema { target = before })
            val after = schema { location = at("/after") }
            val inner = typed(OBJECT)
            inner.location = at("/after/anyOf/0")
            inner.properties = mapOf("next" to schema { target = after })
            after.anyOf = listOf(inner, typed(NULL))

            (before to after).compared().rules() shouldBe listOf(ANY_OF)
        }
    }

    context("schemas that mean the same") {
        test("are equal when one of them wraps the other in an allOf") {
            val wrapped = schema { allOf = listOf(schema { target = needing(ID) }) }

            (needing(ID) to wrapped).compared().changes.shouldBeEmpty()
            (wrapped to needing(ID)).compared().changes.shouldBeEmpty()
        }

        test("report only the schema an allOf adds") {
            val joined = schema { allOf = listOf(needing(ID), needing("name")) }

            (needing(ID) to joined).outcome() shouldBe listOf(ALL_OF to narrowedInRequest)
            (joined to needing(ID)).outcome() shouldBe listOf(ALL_OF to widenedInRequest)
            (joined to schema()).outcome() shouldBe listOf(ALL_OF to widenedInRequest)
        }

        test("are equal when they write a default or a number differently") {
            val floors = schema {
                minLength = number(0L)
                minItems = number(0L)
                minProperties = number(0L)
                items = schema { isAccepting = true }
            }
            val whole = schema { multipleOf = NumberValue.parseOrNull("1") }
            val pointed = schema { multipleOf = NumberValue.parseOrNull("1.0") }

            (schema() to floors).compared().changes.shouldBeEmpty()
            (floors to schema()).compared().changes.shouldBeEmpty()
            (whole to pointed).compared().changes.shouldBeEmpty()
            (schema() to schema { isAccepting = true }).compared().changes.shouldBeEmpty()
        }
    }

    context("objects") {
        test("compare a missing schema of further properties as one that accepts everything") {
            val valued = schema { additionalProperties = typed(STRING) }

            (schema() to valued).outcome() shouldBe listOf(ACCEPTS to narrowedInRequest)
            (valued to schema()).outcome() shouldBe listOf(ACCEPTS to widenedInRequest)
            (valued to schema()).outcome(Direction.Response) shouldBe listOf(ACCEPTS to narrowedInRequest)
        }

        test("report a name that is no longer required") {
            val before = schema { required = listOf(ID) }
            val described = schema { properties = mapOf(ID to schema()) }

            (before to schema()).outcome(Direction.Response) shouldBe listOf(PROPERTY_OPTIONAL to narrowedInRequest)
            val expected = listOf(PROPERTY_ADDED, PROPERTY_OPTIONAL)
            (before to described).compared(Direction.Response).rules() shouldBe expected
        }

        test("break the side a property that comes or goes is missing on") {
            val removed = listOf(PROPERTY_REMOVED to breaksBoth)
            (needing(ID) to typed(OBJECT)).outcome() shouldBe removed
            (closed(ID) to closed()).outcome() shouldBe listOf(PROPERTY_REMOVED to narrowedInRequest)
            (closed() to closed(ID)).outcome() shouldBe listOf(PROPERTY_ADDED to widenedInRequest)
            val added = listOf(PROPERTY_ADDED to narrowedInRequest)
            (closed() to closed(ID)).outcome(Direction.Response) shouldBe added
        }

        test("report a property that becomes visible or hidden in a direction") {
            val hidden = schema { isReadOnly = true }
            val secret = schema { isWriteOnly = true }
            val before = schema {
                properties = mapOf(ID to hidden)
                required = listOf(ID)
            }
            val visible = schema {
                properties = mapOf(ID to schema())
                required = listOf(ID)
            }
            val gone = schema {
                properties = mapOf(ID to secret)
                required = listOf(ID)
            }

            (before to visible).outcome() shouldBe listOf("required-property-added" to narrowedInRequest)
            (visible to gone).outcome(Direction.Response) shouldBe listOf(PROPERTY_REMOVED to narrowedInRequest)
        }

        test("report properties that need others") {
            val before = schema { dependentRequired = mapOf(CAT to listOf(ID)) }

            (schema() to before).outcome() shouldBe listOf(DEPENDENT_REQUIRED to narrowedInRequest)
            (before to schema()).outcome() shouldBe listOf(DEPENDENT_REQUIRED to widenedInRequest)
            val more = schema { dependentRequired = mapOf(CAT to listOf(ID, "name")) }
            (before to more).outcome() shouldBe listOf(DEPENDENT_REQUIRED to narrowedInRequest)
        }
    }

    context("subtypes") {
        test("are compared by the value that names them") {
            (told(value = CAT, type = INTEGER) to told(value = CAT, type = STRING)).outcome() shouldBe
                listOf("type-changed" to breaksBoth)
            (told(value = CAT, type = INTEGER) to told(value = CAT, type = INTEGER)).compared().changes.shouldBeEmpty()
        }

        test("report a value that comes or goes") {
            val expected = listOf(DISCRIMINATOR to narrowedInRequest, DISCRIMINATOR to widenedInRequest)

            (told(value = CAT, type = INTEGER) to told(value = "kitty", type = INTEGER)).outcome() shouldBe expected
        }

        test("are not compared once the discriminator is gone or the steps run out") {
            val gone = listOf(DISCRIMINATOR to breaksBoth)
            (told(value = CAT, type = INTEGER) to schema()).outcome() shouldBe gone
            (schema() to told(value = CAT, type = INTEGER)).outcome() shouldBe gone
            val pair = told(value = CAT, type = INTEGER) to told(value = CAT, type = STRING)
            pair.compared { limits { maximumNodes = 1L } }.rules() shouldBe listOf(INCOMPLETE)
        }
    }

    context("keywords the comparison does not judge") {
        test("break both sides once a schema in them changes") {
            (conditioned(STRING) to conditioned(STRING)).compared().changes.shouldBeEmpty()
            (conditioned(STRING) to schema()).outcome() shouldBe listOf(INCOMPLETE to breaksBoth)
            val both = typed(STRING, INTEGER)
            val wider = schema { conditions = mapOf("not" to both) }
            (conditioned(STRING) to wider).outcome() shouldBe listOf("type-widened" to breaksBoth)
            (schema() to conditioned(STRING)).outcome() shouldBe listOf(INCOMPLETE to breaksBoth)
        }

        test("are reported once their value changes") {
            val before = schema { details = mapOf("minContains" to 1) }
            val after = schema { details = mapOf("minContains" to 2) }

            (before to before).compared().changes.shouldBeEmpty()
            (before to after).outcome() shouldBe listOf(INCOMPLETE to breaksBoth)
        }
    }

    context("schemas at long places") {
        test("are told apart by the whole place") {
            val before = schema {
                properties = mapOf("a" to placed(name = "a", type = STRING), "b" to placed(name = "b", type = STRING))
            }
            val after = schema {
                properties = mapOf("a" to placed(name = "a", type = STRING), "b" to placed(name = "b", type = INTEGER))
            }

            (before to after).compared().rules() shouldBe listOf("type-changed")
        }
    }

    context("a reversed log") {
        test("records what breaks clients as breaking providers") {
            val log = ChangeLog("test", ComparisonBuilder().build())
            val comparison = SchemaComparison(log.reversed())

            comparison.compare(baseline = typed(STRING), candidate = typed(STRING, NULL), direction = Direction.Request)

            val recorded = log.comparison()
            recorded.impacts() shouldBe listOf(narrowedInRequest)
        }
    }
})
