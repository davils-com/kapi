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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.Yaml
import com.davils.kaml.core.node.YamlNode
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.petstoreUri
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain

private const val DOCUMENTS: Int = 400
private const val PET: String = $$"{$ref: '#/definitions/Pet'}"

private val document: List<String> = listOf(
    SWAGGER,
    "info: {title: Pets, version: '1'}",
    "host: example.com",
    "schemes: [https, http]",
    "consumes: [application/json]",
    "produces: [application/json, text/csv]",
    "parameters:",
    "  Limit: {name: limit, in: query, type: integer, exclusiveMaximum: true, maximum: 9}",
    "  Pet: {name: pet, in: body, required: true, schema: $PET}",
    "responses:",
    "  Pets: {description: ok, schema: {type: array, items: $PET}, headers: {X-Next: {type: string}}}",
    "securityDefinitions:",
    "  basic: {type: basic, description: Basic}",
    "  oauth: {type: oauth2, flow: application, tokenUrl: 'https://example.com', scopes: {read: Read}}",
    "definitions:",
    "  Pet: {type: object, required: [name], properties: {name: {type: string, x-nullable: true}}}",
    "paths:",
    "  /pets/{id}:",
    "    parameters: [{name: id, in: path, required: true, type: integer}]",
    "    get:",
    "      produces: [text/csv]",
    $$"      parameters: [{$ref: '#/parameters/Limit'}, {name: a, in: query, type: array, items: {type: string}}]",
    $$"      responses: {'200': {$ref: '#/responses/Pets'}}",
    "    put:",
    $$"      parameters: [{$ref: '#/parameters/Pet'}, {$ref: '#/paths/~1pets~1{id}/get/parameters/1'}]",
    "      responses: {'204': {description: done, examples: {text/csv: a}}}",
    "    post:",
    "      consumes: [multipart/form-data]",
    "      parameters: [{name: file, in: formData, type: file, required: true}, {name: b, in: formData, type: string}]",
    "      responses: {'204': {description: done}}",
)

class ChangedDocumentsTest : FunSpec({
    test("a changed Swagger document is read or refused with diagnostics, never with an exception") {
        val root = nodeOfLines(document) as YamlNode.Mapping
        repeat(DOCUMENTS) { seed ->
            val changes = TreeChanges(Choices(seed), root)
            val source = Source.Text(Yaml.Default.emit(changes.changed()), petstoreUri)
            withClue("seed $seed") {
                val reading = OpenApi.reader().read(source)
                val codes = reading.codes()

                codes shouldContain DiagnosticCodes.VERSION_UPGRADED
                codes shouldNotContain DiagnosticCodes.UPGRADE_FAILED
            }
        }
    }
})
