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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.codegen.core.Codegen
import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.LIST_PETS
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.readAt
import com.davils.kapi.codegen.core.fixture.readWith
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.textOf
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val SHARED: String = "shared.yaml"

private const val SHARED_URI: String = "file:/work/specs/shared.yaml"

private val shared: List<String> = schemas(listOf("Money: {type: object, properties: {amount: {type: integer}}}"))

private fun patching(keyword: String): List<String> {
    val price = $$"{$ref: '$$SHARED#/components/schemas/Money'}"
    val content = "{application/json: {schema: {type: object, properties: {price: $price}}}}"
    return get(LIST_PETS, "requestBody: {required: true, content: $content}", keyword)
}

private suspend fun generationOf(lines: List<String>): Generation {
    val sharedGenerator = Codegen.openApi {
        packageName = "com.example.shared"
        apiName = "Shared"
    }
    val generated = sharedGenerator.generate(readAt(DocumentUri(SHARED_URI), shared).document)
    val catalog = generated.shouldBeInstanceOf<Generation.Generated>().catalog
    val reading = readWith(mapOf(DocumentUri(SHARED_URI) to textOf(shared)), lines)
    return generator { artifacts = setOf(Artifact.Models, Artifact.Client) }.generate(
        reading.document,
        catalogs = listOf(catalog),
    )
}

class ForeignPatchTest : FunSpec({
    test("a patch is refused when an object nested in it belongs to another document, which writes no patch shape") {
        generationOf(patching("x-kapi-tri-state: false")).codes() shouldBe emptyList()
        generationOf(patching("x-kapi-tri-state: true")).codes() shouldBe listOf(CodegenCodes.OPERATION_UNSUPPORTED)
    }
})
