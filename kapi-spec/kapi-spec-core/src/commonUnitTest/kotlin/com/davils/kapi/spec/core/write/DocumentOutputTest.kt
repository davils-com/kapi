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

package com.davils.kapi.spec.core.write

import com.davils.kaml.core.Yaml
import com.davils.kaml.core.YamlParseResult
import com.davils.kaml.core.node.YamlNode
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private fun parsed(text: String): YamlNode {
    val result = Yaml.Default.parse(text)
    val stream = result.shouldBeInstanceOf<YamlParseResult.Parsed>().stream
    return stream.single.shouldNotBeNull().root
}

class DocumentOutputTest : FunSpec({
    context("the text of a document") {
        val root = parsed("{openapi: 3.1.0, info: {title: Pets}, tags: [a, 'true']}")

        test("reads back as the same tree") {
            parsed(DocumentOutput.write(root)) shouldBe root
        }

        test("holds at most as many characters as allowed") {
            val text = DocumentOutput.write(root)

            DocumentOutput.write(root, maximumOutputLength = text.length) shouldBe text
            shouldThrow<IllegalStateException> { DocumentOutput.write(root, maximumOutputLength = text.length - 1) }
        }

        test("is refused with a limit outside its bounds") {
            shouldThrow<ValidationException> { DocumentOutput.write(root, maximumOutputLength = 0) }
        }
    }
})
