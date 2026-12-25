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

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.core.node.string
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.openapi.DiagnosticCodes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val PATHS: String = "paths:"

private const val PETS: String = "  /pets:"

private const val POST: String = "    post:"

private const val RESPONSES: String = "      responses: {}"

private const val PATHS_KEY: String = "paths"

private const val PET_PATH: String = "/pets"

private const val PARAMETERS: String = "parameters"

private const val REFERENCE: String = $$"$ref"

private val Upgraded.post: YamlNode? get() = root[PATHS_KEY][PET_PATH]["post"]

class OperationUpgradeTest : FunSpec({
    context("an operation") {
        test("has no responses when it lists none") {
            val upgrade = upgraded(PATHS, PETS, "    post: {operationId: create}")

            upgrade.post["operationId"].string() shouldBe "create"
            upgrade.post["responses"].shouldBeNull()
        }

        test("takes its own body over the body of its path") {
            val upgrade = upgraded(
                PATHS,
                PETS,
                "    parameters: [{name: shared, in: body, schema: {type: string}}]",
                POST,
                "      parameters: [{name: own, in: body, schema: {type: integer}}]",
                RESPONSES,
            )
            val schema = upgrade.post["requestBody"]["content"]["application/json"]["schema"]

            schema["type"].string() shouldBe "integer"
        }

        test("inherits the body of its path when it has none") {
            val upgrade = upgraded(
                PATHS,
                PETS,
                "    parameters: [{name: shared, in: body, schema: {type: string}}]",
                "    post: {responses: {}}",
            )
            val schema = upgrade.post["requestBody"]["content"]["application/json"]["schema"]

            schema["type"].string() shouldBe "string"
        }

        test("notes a form field that may be empty, which OpenAPI 3 cannot say") {
            val upgrade = upgraded(
                PATHS,
                PETS,
                POST,
                "      parameters: [{name: note, in: formData, type: string, allowEmptyValue: true}]",
                RESPONSES,
            )

            val note = upgrade.notes.single()
            note.code shouldBe DiagnosticCodes.UPGRADE_LOSSY
            note.location?.pointer shouldBe JsonPointer.of(PATHS_KEY, PET_PATH, "post", PARAMETERS, "0")
        }

        test("takes a parameter without a place once when the path declares it too") {
            val upgrade = upgraded(
                PATHS,
                PETS,
                "    parameters: [{name: q, type: string}]",
                "    post: {parameters: [{name: q, type: integer}, {name: b, in: body, schema: {}}], responses: {}}",
            )

            val parameters = upgrade.post[PARAMETERS].shouldBeInstanceOf<YamlNode.Sequence>()
            parameters.items.size shouldBe 1
        }

        test("keeps every entry whose key is no text") {
            val upgrade = upgraded(
                PATHS,
                "  /pets: {? [1] : a, post: {? [2] : b, parameters: [{$REFERENCE: '#/parameters/P'}], responses: {}}}",
                "parameters: {? [3] : c, P: {name: p, in: query, type: string}}",
                "definitions: {A: {? [4] : d, properties: {? [5] : e, a: {type: file}}}}",
            )
            val schemas = upgrade.root["components"]["schemas"]
            val reference = "{$REFERENCE: '#/components/parameters/P'}"

            upgrade.root[PATHS_KEY][PET_PATH] shouldBe nodeOf(
                "{? [1] : a, post: {? [2] : b, parameters: [$reference], responses: {}}}",
            )
            schemas shouldBe nodeOf("{A: {? [4] : d, properties: {? [5] : e, a: {type: string, format: binary}}}}")
        }

        test("keeps a header without a name as a parameter, which names no content type") {
            val upgrade = upgraded(
                PATHS,
                PETS,
                POST,
                "      parameters: [{in: header, type: string}]",
                RESPONSES,
            )
            val parameters = upgrade.post[PARAMETERS].shouldBeInstanceOf<YamlNode.Sequence>()

            parameters.items.size shouldBe 1
            val header = parameters.items.single()
            header["in"].string() shouldBe "header"
        }
    }
})
