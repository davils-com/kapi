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

package com.davils.kapi.spec.openapi

import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.fixture.EMPTY_PATHS
import com.davils.kapi.spec.openapi.fixture.Resources
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.nested
import com.davils.kapi.spec.openapi.fixture.petstoreUri
import com.davils.kapi.spec.openapi.fixture.readingAtHardDepth
import com.davils.kapi.spec.openapi.fixture.yamlOf
import com.davils.kapi.spec.testing.Corpus
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith

private val sparse: List<String> = listOf(
    "components:",
    "  schemas:",
    "    A: {type: [string, 'null'], default: null}",
    "  headers:",
    "    Plain: {}",
    "  responses:",
    "    Gone: {description: Gone}",
    $$"    Same: {$ref: '#/components/responses/Gone', summary: Short, description: Long}",
    "  securitySchemes:",
    "    oauth: {type: oauth2, flows: {implicit: {authorizationUrl: https://example.com, scopes: {}}}}",
    "webhooks:",
    "  changed: {post: {responses: {x-note: none}}}",
)

private suspend fun documentOf(source: Source): Document {
    val reading = OpenApi.reader().read(source)
    val read = (reading as? Reading.Read)?.document
    val partial = (reading as? Reading.Invalid)?.partial
    return checkNotNull(read ?: partial)
}

private suspend fun rewritten(source: Source.Text): Pair<Document, Document> {
    val first = documentOf(source)
    val second = documentOf(Source.Text(OpenApi.write(first), source.uri))
    return first to second
}

private const val DEEP: Int = 300

class WritingTest : FunSpec({
    context("a written document") {
        test("may nest deeper than a YAML text does by default") {
            val deep = nested(open = "[", leaf = "1", close = "]", levels = DEEP)
            val document = readingAtHardDepth(listOf(EMPTY_PATHS, "x-deep: $deep")).document()

            val source = Source.Text(OpenApi.write(document), petstoreUri)
            val reader = OpenApi.reader { limits { maximumDepth = ReadLimits.HARD_DEPTH } }

            reader.read(source).document() shouldBe document
        }

        test("is no longer than the limit, or nothing of it is returned") {
            val document = readingAtHardDepth(listOf(EMPTY_PATHS)).document()
            val text = OpenApi.write(document)

            OpenApi.write(document, maximumOutputLength = text.length) shouldBe text
            shouldThrow<IllegalStateException> { OpenApi.write(document, maximumOutputLength = text.length - 1) }
            shouldThrow<ValidationException> { OpenApi.write(document, maximumOutputLength = 0) }
        }

        test("starts with its version") {
            val document = documentOf(Corpus.openApi("petstore"))

            OpenApi.write(document) shouldStartWith "openapi: 3.1.0"
        }

        test("reads back as the document it was written from, for every document of the corpus") {
            Corpus.openApiNames.forEach { name ->
                val [first, second] = rewritten(Corpus.openApi(name))

                val differing = name.takeIf { second != first }

                differing shouldBe null
            }
        }

        test("keeps what a document leaves out and what it writes in its shortest form") {
            val [first, second] = rewritten(Source.Text(yamlOf(head31 + sparse), petstoreUri))
            val written = OpenApi.write(first)

            second shouldBe first
            written shouldContain "summary: Short"
            written shouldContain "default: null"
            written shouldNotContain "paths:"
        }

        test("keeps every field of OpenAPI 3.2 and reads back as the document it was written from") {
            val [first, second] = rewritten(Corpus.openApi("openapi-32"))
            val written = OpenApi.write(first)
            val fields = listOf(
                $$"$self:",
                "query:",
                "additionalOperations:",
                "in: querystring",
                "style: cookie",
                "itemSchema:",
                "prefixEncoding:",
                "itemEncoding:",
                "mediaTypes:",
                "parent: catalog",
                "kind: nav",
                "name: production",
                "summary: Copied",
                "oauth2MetadataUrl:",
                "deviceAuthorization:",
                "deviceAuthorizationUrl:",
                "deprecated: true",
                "defaultMapping: Item",
                "dataValue:",
                "serializedValue:",
                "nodeType: attribute",
            )

            second shouldBe first
            fields.filterNot { field -> field in written } shouldBe emptyList()
        }

        test("reads back as the document it was written from, for the document that uses every object") {
            val source = Source.Text(Resources.text("everything.yaml"), petstoreUri)
            val [first, second] = rewritten(source)

            second shouldBe first
        }
    }
})
