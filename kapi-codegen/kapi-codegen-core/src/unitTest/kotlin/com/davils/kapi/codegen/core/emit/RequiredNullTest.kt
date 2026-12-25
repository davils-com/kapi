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

package com.davils.kapi.codegen.core.emit

import com.davils.kapi.codegen.core.fixture.KotlinCompilation
import com.davils.kapi.codegen.core.fixture.generatedOf
import com.davils.kapi.codegen.core.fixture.pet
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.decodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

private const val PET: String = "com.example.petstore.model.PetstorePet"

private val entry: List<String> = pet(
    "id: {type: string}",
    "deletedAt: {type: [string, 'null']}",
    "note: {type: string}",
    required = "id, deletedAt",
)

class RequiredNullTest : FunSpec({
    test("a generated model writes a required property that is null and leaves out an optional one") {
        val content = KotlinCompilation.loaded(generatedOf(schemas(entry)).files) { loader ->
            val type = loader.loadClass(PET)
            val constructor = type.getConstructor(String::class.java, String::class.java, String::class.java)
            val codec = Codecs.Default.codecFor(MediaType.Json).shouldNotBeNull()
            codec.encode(Json.serializersModule.serializer(type), constructor.newInstance("1", null, null))
        }

        content.decodeToString() shouldBe """{"id":"1","deletedAt":null}"""
    }
})
