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

package com.davils.kapi.mcp.operation

import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.operation.fixture.objectOf
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val DATED: String = """{"properties": {"at": {"type": "string", "format": "date-time"}}}"""

private fun SchemaCompiler.checkOf(schema: String): SchemaCheck =
    compile(objectOf(schema)).shouldBeInstanceOf<Outcome.Success<SchemaCheck>>().value

class JsonSchemasTest : FunSpec({
    test("a value that breaks its schema is told where and why") {
        val check = jsonSchemas().checkOf(DATED)
        val problem = check.problemsOf(objectOf("""{"at": 7}""")).single()

        problem.pointer shouldBe "/at"
        problem.message shouldContain "string"
        check.problemsOf(objectOf("""{"at": "today"}""")).shouldBeEmpty()
    }

    test("a format is checked when that is asked for") {
        val check = jsonSchemas(isFormatAsserted = true).checkOf(DATED)

        check.problemsOf(objectOf("""{"at": "today"}""")).shouldHaveSize(1)
        check.problemsOf(objectOf("""{"at": "2026-12-30T00:00:00Z"}""")).shouldBeEmpty()
    }

    test("a schema that leads to another document is refused, and nothing is loaded") {
        val refused = jsonSchemas().compile(objectOf($$"""{"$ref": "https://example.com/pet.json"}"""))

        refused.shouldBeInstanceOf<Outcome.Failure<String>>().failure shouldContain "example.com"
    }

    test("a check that takes too long is a problem of the value, not a failure") {
        val schemas = jsonSchemas { maximumInstanceDepth = 2 }
        val check = schemas.checkOf("""{"type": "object"}""")

        check.problemsOf(objectOf("""{"a": {"b": {"c": {"d": 1}}}}""")).shouldHaveSize(1)
    }
})
