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
import io.kotest.matchers.shouldBe

private const val ANSWER: String = "responses: {'200': {description: OK}}"

private const val LIMIT: String = "parameters: [{name: limit, in: query, required: true, schema: {type: integer}}]"

private fun document(beside: String, behind: String): String = $$"""
    |paths:
    |  /pets: {$ref: '#/components/pathItems/First'$$beside}
    |components:
    |  pathItems:
    |    First: {$ref: '#/components/pathItems/Second'}
    |    Second: {get: {$$ANSWER}$$behind}
""".trimMargin()

private val post: String = ", post: {$ANSWER}"

class PathReferenceTest : FunSpec({
    test("an operation is removed behind several references and beside one") {
        val without = document(beside = "", behind = "")

        listOf(document(beside = "", behind = post), document(beside = post, behind = "")).forEach { with ->
            (with to without).rules() shouldBe listOf("operation-removed")
            (without to with).rules() shouldBe listOf("operation-added")
        }
    }

    test("a parameter beside a reference is a parameter of the operations behind it") {
        val without = document(beside = "", behind = "")
        val with = document(beside = ", $LIMIT", behind = "")

        (without to with).rules() shouldBe listOf("parameter-required-added")
    }

    test("a chain longer than the limit of the comparison is reported as not compared") {
        val with = document(beside = "", behind = post)
        val without = document(beside = "", behind = "")

        val rules = (with to without).rules { limits { maximumReferenceHops = 1 } }

        rules shouldBe listOf("incomplete")
    }
})
