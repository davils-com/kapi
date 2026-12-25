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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.DocumentBuilder
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.fixture.rewritten
import com.davils.kapi.spec.openapi.model.component.ComponentsBuilder
import com.davils.kapi.spec.openapi.model.content.MediaTypeBuilder
import com.davils.kapi.spec.openapi.model.content.RequestBodyBuilder
import com.davils.kapi.spec.openapi.model.path.Method
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.OperationBuilder
import com.davils.kapi.spec.openapi.model.path.PathItemBuilder
import com.davils.kapi.spec.openapi.model.schema.DiscriminatorBuilder
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinitionBuilder
import com.davils.kapi.spec.openapi.model.schema.SchemaType
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val CAT: String = "Cat"

private const val TYPE_CHANGED: String = "type-changed"

private fun typed(type: SchemaType): Schema {
    val builder = SchemaDefinitionBuilder()
    builder.types += type
    return builder.build()
}

private fun told(target: String): Schema {
    val discriminator = DiscriminatorBuilder()
    discriminator.propertyName = "kind"
    discriminator.mapping["cat"] = target
    val builder = SchemaDefinitionBuilder()
    builder.discriminator = discriminator.build()
    return builder.build()
}

private fun receiving(schema: Schema): Operation {
    val media = MediaTypeBuilder()
    media.schema = schema
    val body = RequestBodyBuilder()
    body.content["application/json"] = Referable.Inline(media.build())
    val operation = OperationBuilder()
    operation.requestBody = Referable.Inline(body.build())
    return operation.build()
}

private fun documentOf(schema: Schema, cat: SchemaType? = SchemaType.String): Document {
    val item = PathItemBuilder()
    item.operations[Method.Post] = receiving(schema)
    val components = ComponentsBuilder()
    val document = DocumentBuilder()
    document.webhooks["paid"] = item.build()
    cat?.let { type ->
        components.schemas[CAT] = typed(type)
        document.components = components.build()
    }
    return document.build()
}

private fun rules(before: Document, after: Document): List<String> =
    OpenApi.compare(baseline = before, candidate = after).changes.map(::ruleOf)

class BuiltDocumentsTest : FunSpec({
    context("documents that were built and have no places") {
        test("are compared operation by operation") {
            val before = documentOf(typed(SchemaType.String))

            rules(before, documentOf(typed(SchemaType.String))).shouldBeEmpty()
            rules(before, documentOf(typed(SchemaType.Integer))) shouldBe listOf(TYPE_CHANGED)
        }

        test("are compared by the schemas a discriminator names") {
            val before = documentOf(told(CAT))

            rules(before, documentOf(told(CAT), cat = SchemaType.Integer)) shouldBe listOf(TYPE_CHANGED)
        }

        test("are compared to a document that was read") {
            val built = documentOf(typed(SchemaType.String))
            val read = built.rewritten()

            rules(before = built, after = read).shouldBeEmpty()
            rules(before = read, after = documentOf(typed(SchemaType.Integer))) shouldBe listOf(TYPE_CHANGED)
        }

        test("need no components") {
            val before = documentOf(told(CAT), cat = null)

            rules(before, before).shouldBeEmpty()
            rules(before, documentOf(told("Dog"), cat = null)) shouldBe listOf("incomplete")
        }

        test("report a target of a discriminator that no document can resolve once it changes") {
            val before = documentOf(told("cats.yaml#/Cat"))

            rules(before, before).shouldBeEmpty()
            rules(before, documentOf(told("cat.yaml#/Cat"))) shouldBe listOf("incomplete")
        }
    }
})
