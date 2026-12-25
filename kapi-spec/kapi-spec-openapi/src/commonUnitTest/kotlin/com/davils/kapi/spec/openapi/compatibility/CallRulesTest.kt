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

package com.davils.kapi.spec.openapi.compatibility

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val TYPE_CHANGED: String = "type-changed"

private const val NULLABLE_ADDED: String = "nullable-added"

private const val WEBHOOK_REMOVED: String = "webhook-removed"

private const val WEBHOOK_ADDED: String = "webhook-added"

private const val NO_WEBHOOKS: String = "webhooks: {}"

private const val INTEGER: String = "integer"

private const val STRING: String = "string"

private const val INCOMPLETE: String = "incomplete"

private const val NULLABLE: String = "[integer, 'null']"

private fun operation(body: String = INTEGER, answer: String = INTEGER, required: Boolean = false): String = """
    |    post:
    |      requestBody:
    |        required: $required
    |        content: {application/json: {schema: {type: $body}}}
    |      responses:
    |        '200':
    |          description: OK
    |          content: {application/json: {schema: {type: $answer}}}
""".trimMargin()

private fun webhook(operation: String): String = """
    |webhooks:
    |  paid:
    |$operation
""".trimMargin()

private fun callback(operation: String): String = $$"""
    |paths:
    |  /orders:
    |    post:
    |      callbacks:
    |        paid:
    |          '{$request.body#/url}':
    |$$operation
    |      responses: {'200': {description: OK}}
""".trimMargin()

private fun indented(operation: String): String = operation.prependIndent("        ")

private val plain: String = """
    |paths:
    |  /orders:
    |    post:
    |      responses: {'200': {description: OK}}
""".trimMargin()

private val leading: String = $$"""
    |paths:
    |  /orders:
    |    post:
    |      callbacks: {paid: {$ref: '#/components/callbacks/Paid'}}
    |      responses: {'200': {description: OK}}
    |components:
    |  callbacks:
    |    Paid:
    |      '{$request.body#/url}':
    |        post:
    |          callbacks: {paid: {$ref: '#/components/callbacks/Paid'}}
    |          requestBody: {content: {application/json: {schema: {type: integer}}}}
    |          responses: {'200': {description: OK}}
""".trimMargin()

private fun callbacks(name: String, operation: String): String = $$"""
    |      callbacks:
    |        $$name:
    |          '{$request.body#/$$name}':
    |$$operation
""".trimMargin()

class CallRulesTest : FunSpec({
    context("webhooks") {
        test("that come or go are reported") {
            val before = webhook(operation())

            (before to plain).rules() shouldBe listOf("path-added", WEBHOOK_REMOVED)
            (before to NO_WEBHOOKS).outcome() shouldBe listOf(WEBHOOK_REMOVED to clientsBreak)
            (NO_WEBHOOKS to before).outcome() shouldBe listOf(WEBHOOK_ADDED to providersBreak)
            (before to before.replace(oldValue = "post:", newValue = "put:")).rules() shouldBe
                listOf(WEBHOOK_REMOVED, WEBHOOK_ADDED)
        }

        test("that lead nowhere are reported instead of being compared") {
            val missing = $$"webhooks: {paid: {$ref: '#/components/pathItems/Missing'}}"

            (missing to webhook(operation())).rules() shouldBe listOf(INCOMPLETE)
            (webhook(operation()) to missing).rules() shouldBe listOf(INCOMPLETE)
        }

        test("are judged as requests the provider sends") {
            val before = webhook(operation())

            (before to webhook(operation(body = NULLABLE))).outcome() shouldBe listOf(NULLABLE_ADDED to clientsBreak)
            (before to webhook(operation(answer = NULLABLE))).outcome() shouldBe
                listOf(NULLABLE_ADDED to providersBreak)
            (before to webhook(operation(required = true))).outcome() shouldBe
                listOf("request-body-required" to providersBreak)
            (before to webhook(operation(body = STRING))).outcome() shouldBe listOf(TYPE_CHANGED to bothBreak)
        }
    }

    context("callbacks") {
        test("that come or go are reported") {
            val before = callback(indented(operation()))

            (before to plain).outcome() shouldBe listOf("callback-removed" to clientsBreak)
            (plain to before).outcome() shouldBe listOf("callback-added" to providersBreak)
            (before to before).rules().shouldBeEmpty()
        }

        test("are judged as requests the provider sends") {
            val before = callback(indented(operation(body = NULLABLE)))
            val after = callback(indented(operation()))

            (before to after).outcome() shouldBe listOf("nullable-removed" to providersBreak)
            (after to before).outcome() shouldBe listOf(NULLABLE_ADDED to clientsBreak)
        }

        test("that lead nowhere are reported instead of being compared") {
            val before = $$"""
                |paths:
                |  /orders:
                |    post:
                |      callbacks: {paid: {$ref: '#/components/callbacks/Missing'}}
                |      responses: {'200': {description: OK}}
            """.trimMargin()

            (before to before).rules() shouldBe listOf(INCOMPLETE)
        }

        test("that nest deeper than the limits make the comparison incomplete") {
            val inner = callbacks(name = "closed", operation = indented(operation()))
            val outer = "            post:\n              responses: {'200': {description: OK}}\n"
            val nested = plain + "\n" + callbacks(name = "paid", operation = outer + indented(inner))
            val changed = nested.replace(oldValue = INTEGER, newValue = STRING)

            (nested to changed).rules { limits { maximumDepth = 2 } }.distinct() shouldBe listOf(TYPE_CHANGED)
            (nested to changed).rules { limits { maximumDepth = 1 } } shouldBe listOf(INCOMPLETE)
        }

        test("that lead back to themselves end") {
            (leading to leading).rules().shouldBeEmpty()
            (leading to leading.replace(oldValue = INTEGER, newValue = STRING)).rules() shouldBe listOf(TYPE_CHANGED)
        }
    }
})
