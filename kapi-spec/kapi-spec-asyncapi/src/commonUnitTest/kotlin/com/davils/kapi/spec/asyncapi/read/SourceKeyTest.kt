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

package com.davils.kapi.spec.asyncapi.read

import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.fixture.codes
import com.davils.kapi.spec.asyncapi.fixture.head
import com.davils.kapi.spec.asyncapi.fixture.reading
import com.davils.kapi.spec.asyncapi.fixture.readingWith
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private val part: DocumentUri = DocumentUri("memory:/api/part.yaml")

class SourceKeyTest : FunSpec({
    test("keys that differ only in their type are reported in a document a reference names") {
        val messages = "messages: {1: {name: first}, '1': {name: second}}\n"

        val reading = readingWith(mapOf(part to messages), $$"channels: {chat: {$ref: part.yaml}}")

        val diagnostic = reading.diagnostics.single()
        diagnostic.code shouldBe DiagnosticCodes.SOURCE_KEY_DUPLICATE
        diagnostic.location?.run { pointer.text } shouldBe "/messages/1"
    }

    test("a declared version of YAML does not accept merge keys") {
        val lines = listOf("%YAML 1.1", "---") + head + "components: {schemas: {A: {<<: {type: string}}}}"

        reading(lines).codes() shouldBe listOf(DiagnosticCodes.SOURCE_MERGE_KEY)
        reading(lines) { hasMergeKeys = true }.codes() shouldBe emptyList()
    }
})
