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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.kotlinTextOf
import com.davils.kapi.codegen.core.fixture.readWith
import com.davils.kapi.codegen.core.fixture.textOf
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private const val ANSWER: String = "responses: {'204': {description: OK}}"

private const val ORDER: String = "requestBody: {required: true, content: {application/json: {schema: {type: string}}}}"

private const val ID: String = "{name: id, in: path, required: true, schema: {type: string}}"

private val orders: String =
    "parameters: [$ID], get: {operationId: readOrder, $ANSWER}, put: {operationId: placeOrder, $ORDER, $ANSWER}"

private val paid: String = "post: {operationId: orderPaid, $ORDER, $ANSWER}"

private val shipped: String = "post: {operationId: orderShipped, $ORDER, $ANSWER}"

private val shared: DocumentUri = DocumentUri("file:/work/specs/paths.yaml")

private fun document(orders: String, paid: String, shipped: String): List<String> = listOf(
    "paths:",
    "  '/orders/{id}': {$orders}",
    "  /subscriptions:",
    "    post:",
    "      operationId: subscribe",
    "      $ANSWER",
    "      callbacks: {paid: {'https://hooks.example.com/paid': {$paid}}}",
    "webhooks:",
    "  shipped: {$shipped}",
)

private fun referring(target: String): List<String> = document(
    orders = $$"$ref: '$$target/Orders'",
    paid = $$"$ref: '$$target/Paid'",
    shipped = $$"$ref: '$$target/Shipped'",
)

private val items: List<String> = listOf(
    "components:",
    "  pathItems:",
    "    Orders: {$orders}",
    "    Paid: {$paid}",
    $$"    Shipped: {$ref: '#/components/pathItems/Sent'}",
    "    Sent: {$shipped}",
)

private suspend fun kotlinOf(lines: List<String>): String {
    val reading = readWith(mapOf(shared to textOf(items)), lines)
    val generator = generator { artifacts = Artifact.entries.toSet() - Artifact.Document - Artifact.Tools }
    val generation = generator.generate(reading.document, reading.sources)
    generation.diagnostics.shouldBeEmpty()
    val text = kotlinTextOf(generation).lines()
    return text.filterNot { line -> "sha256" in line }.joinToString("\n")
}

class PathReferenceTest : FunSpec({
    test("a path, a webhook and a callback behind a reference become the Kotlin of the same path items inline") {
        val inline = kotlinOf(document(orders = orders, paid = paid, shipped = shipped))

        listOf("readOrder", "placeOrder", "orderPaid", "orderShipped").forEach { name -> inline shouldContain name }
        kotlinOf(referring("#/components/pathItems") + items) shouldBe inline
        kotlinOf(referring("paths.yaml#/components/pathItems")) shouldBe inline
    }
})
