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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.content.IconTheme
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NOTE: String = """{"m":1}"""

private const val SIZE: Long = 5

private const val ICONS: String = """"icons":[{"src":"https://a.example/i.png","mimeType":"image/png",""" +
    """"sizes":["48x48"],"theme":"dark"}]"""

private val icon: Icon =
    Icon(uri = "https://a.example/i.png", mediaType = "image/png", sizes = listOf("48x48"), theme = IconTheme.Dark)

private val full: Contribution = contribution("n") {
    tool("t") {
        title = "T"
        description = "Does it."
        input = objectOf("""{"type":"object","oneOf":[{}]}""")
        output = objectOf("""{"type":"object"}""")
        metadata = objectOf(NOTE)
        icon(icon)
        hints { isReadOnly = true }
        handle { ToolResult.text("") }
    }
    resource(uri = "a:r", name = "r") {
        title = "R"
        description = "Is it."
        mediaType = "text/plain"
        size = SIZE
        metadata = objectOf(NOTE)
        icon(icon)
        read { ResourceMissing }
    }
    template(uriTemplate = "a:{t}", name = "e") {
        title = "E"
        description = "Are they."
        mediaType = "text/plain"
        metadata = objectOf(NOTE)
        icon(icon)
        read { ResourceMissing }
    }
    prompt("p") {
        title = "P"
        description = "Asks it."
        metadata = objectOf(NOTE)
        icon(icon)
        argument("a") {
            title = "A"
            description = "What."
            isRequired = true
        }
        render { PromptResult(emptyList()) }
    }
}

private val brief: Contribution = contribution("n") {
    tool("t") { handle { ToolResult.text("") } }
    resource(uri = "a:r", name = "r") { read { ResourceMissing } }
    template(uriTemplate = "a:{t}", name = "e") { read { ResourceMissing } }
    prompt("p") { render { PromptResult(emptyList()) } }
}

private fun catalogOf(contribution: Contribution): Catalog {
    val catalog = catalog(SchemaCompiler { Outcome.Success(SchemaCheck { emptyList() }) })
    catalog.add(contribution) shouldBe Outcome.Success(Unit)
    return catalog
}

class DefinitionJsonTest : FunSpec({
    test("a full definition is written whole") {
        val offered = catalogOf(full).snapshot
        DefinitionJson.tool(offered.tools.single()) shouldBe objectOf(
            """{"name":"n_t","title":"T","description":"Does it.","inputSchema":{"type":"object","oneOf":[{}]},""" +
                """"outputSchema":{"type":"object"},"annotations":{"readOnlyHint":true,"destructiveHint":false,""" +
                """"idempotentHint":true,"openWorldHint":true},$ICONS,"_meta":{"m":1}}""",
        )
        DefinitionJson.resource(offered.resources.single()) shouldBe objectOf(
            """{"uri":"a:r","name":"r","title":"R","description":"Is it.","mimeType":"text/plain","size":5,""" +
                """$ICONS,"_meta":{"m":1}}""",
        )
        DefinitionJson.template(offered.templates.single()) shouldBe objectOf(
            """{"uriTemplate":"a:{t}","name":"e","title":"E","description":"Are they.",""" +
                """"mimeType":"text/plain",$ICONS,"_meta":{"m":1}}""",
        )
        DefinitionJson.prompt(offered.prompts.single()) shouldBe objectOf(
            """{"name":"n_p","title":"P","description":"Asks it.","arguments":[{"name":"a","title":"A",""" +
                """"description":"What.","required":true}],$ICONS,"_meta":{"m":1}}""",
        )
    }

    test("a brief definition leaves out what it has not") {
        val offered = catalogOf(brief).snapshot
        DefinitionJson.tool(offered.tools.single()).keys shouldBe setOf("name", "inputSchema", "annotations")
        DefinitionJson.resource(offered.resources.single()) shouldBe objectOf("""{"uri":"a:r","name":"r"}""")
        DefinitionJson.template(offered.templates.single()) shouldBe objectOf("""{"uriTemplate":"a:{t}","name":"e"}""")
        DefinitionJson.prompt(offered.prompts.single()) shouldBe objectOf("""{"name":"n_p"}""")
    }

    test("a party shows its icons") {
        val light = Icon(uri = "https://a.example/i.png", theme = IconTheme.Light)
        Party(name = "a", version = "1", icons = listOf(light)).toJson() shouldBe
            objectOf("""{"name":"a","version":"1","icons":[{"src":"https://a.example/i.png","theme":"light"}]}""")
        Party(name = "a", version = "1").toString() shouldBe """Party("a", "1")"""
    }
})
