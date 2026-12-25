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
package com.davils.kapi.codegen.core.asyncapi

import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.asyncapi.fixture.generationOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration.Companion.seconds

private const val NAME: String = "t.yaml"

private const val MANY: Int = 400

private const val FEW: Int = 5

private fun document(count: Int): String {
    val messages = List(count) { index -> "m$index: {payload: {type: string}}" }
    val operations = List(count) { index -> $$"o$${index}: {action: send, channel: {$ref: '#/channels/room'}}" }
    return listOf(
        "asyncapi: 3.0.0",
        "info: {title: T, version: '1'}",
        "defaultContentType: application/json",
        "servers: {local: {host: localhost, protocol: ws}}",
        "channels: {room: {address: /room, messages: {${messages.joinToString()}}}}",
        "operations: {${operations.joinToString()}}",
    ).joinToString(separator = "\n")
}

class GrowthTest : FunSpec({
    context("operations that carry every message of their channel") {
        test("are refused once their messages multiply").config(timeout = 20.seconds) {
            val generation = generationOf(name = NAME, text = document(MANY)).shouldBeInstanceOf<Generation.Refused>()
            val codes = generation.diagnostics.filter { found -> found.isError }.map { found -> found.code }

            codes shouldBe listOf(GenerationCodes.OPERATION_MESSAGES)
        }

        test("are generated while they are few") {
            val generation = generationOf(name = NAME, text = document(FEW))
            val codes = generation.diagnostics.map { found -> found.code }

            (GenerationCodes.OPERATION_MESSAGES in codes) shouldBe false
        }
    }
})
