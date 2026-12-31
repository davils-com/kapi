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

package com.davils.kapi.codegen.core.emit.tool

import com.davils.kapi.codegen.core.fixture.ServedScenario
import com.davils.kapi.codegen.core.fixture.ServedScenarios
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kapi.runtime.server.security.ApiKeyAuthorizer
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val KEY: String = "test"

private suspend fun played(): List<*> {
    val scenario = ServedScenario(
        document = "tools",
        server = { authorizer("key", ApiKeyAuthorizer { key -> principal("keeper").takeIf { key.reveal() == KEY } }) },
        client = { credentials = credentials { scheme("key") { Secret(KEY) } } },
    )
    return ServedScenarios.run(scenario).shouldBeInstanceOf<List<*>>()
}

private val answers: List<String> = listOf(
    "pets_add_pet ToolHints(isReadOnly=false, isDestructive=false, isIdempotent=true, isOpenWorld=false), " +
        "pets_bookVisit ToolHints(isReadOnly=false, isDestructive=true, isIdempotent=false, isOpenWorld=true), " +
        "pets_changePet ToolHints(isReadOnly=false, isDestructive=true, isIdempotent=false, isOpenWorld=true), " +
        "pets_listPets ToolHints(isReadOnly=true, isDestructive=false, isIdempotent=true, isOpenWorld=true)",
    """error=false structured={"result":[{"id":"2","name":"[a, b] t-1"}]} []""",
    """error=true structured=null [The operation answered with the status 400, {"title":"Not that many"}]""",
    """"/limit": The number 101e0 must be less than or equal to 1e2""",
    """error=false structured={"id":"1","name":"Rex","nickname":"s"} []""",
    """"/body/parent/name": The value has 0 characters but must have at least 1""",
    "error=false structured=null [The operation answered with the status 204]",
    "error=true structured=null [The operation answered with the status 409, gone is changing]",
    "error=false structured=null [a b on monday by assistant, urgent false, note null, for [x, y]]",
    """"/urgent": The schema false allows no value""",
    "Unknown",
    """{"id":"7","name":"Rex"}""",
    "Unknown",
    "[pets_add_pet]",
)

class GeneratedToolsTest : FunSpec({
    test("the tools of a document call the generated server of the same document") {
        played() shouldBe answers
    }
})
