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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.ContributionLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val PATH: String = "path"
private const val ORDERS: String = "orders://{id}{?view,page}"
private const val VIEW: String = "a://x{?view}"
private const val FILE: String = "file:///{path}"
private const val TEXT_FILE: String = "file:///a.txt"

class UriTemplateTest : FunSpec({
    test("reads the variables of a URI") {
        val cases = listOf(
            Triple(first = FILE, second = TEXT_FILE, third = mapOf(PATH to "a.txt")),
            Triple(first = "file:///{+path}", second = "file:///a/b.txt", third = mapOf(PATH to "a/b.txt")),
            Triple(
                first = "repo://{owner}/{name}/issues",
                second = "repo://a/b/issues",
                third = mapOf("owner" to "a", "name" to "b"),
            ),
            Triple(first = "repo://{+path}/raw", second = "repo://a/raw/b/raw", third = mapOf(PATH to "a/raw/b")),
            Triple(first = ORDERS, second = "orders://7", third = mapOf("id" to "7")),
            Triple(first = ORDERS, second = "orders://7?page=2", third = mapOf("id" to "7", "page" to "2")),
            Triple(
                first = "orders://all{/year}{/month}",
                second = "orders://all/2026/12",
                third = mapOf("year" to "2026", "month" to "12"),
            ),
            Triple(first = "a://{path}", second = "a://%C3%A4%2Fb", third = mapOf(PATH to "ä/b")),
            Triple(first = "a://{A_z.9}", second = "a://%c3%a4", third = mapOf("A_z.9" to "ä")),
            Triple(first = "a://{path}", second = "a://😀%20", third = mapOf(PATH to "😀 ")),
            Triple(first = VIEW, second = "a://x?view", third = mapOf("view" to "")),
        )

        cases.forEach { [template, uri, values] ->
            matched(template, uri) shouldBe values
        }
    }

    test("matches nothing that belongs to another template") {
        val cases = listOf(
            FILE to "file:///a/b",
            FILE to "file:///",
            FILE to "http://a",
            FILE to "file:///a?b",
            FILE to "file:///%",
            FILE to "file:///%2",
            FILE to "file:///%zz",
            FILE to "file:///%/0",
            FILE to "file:///%:0",
            FILE to "file:///%G0",
            FILE to "file:///%`0",
            FILE to "file:///%0~",
            FILE to "file:///%C3",
            FILE to "file:///a b",
            "file:///{path}.md" to TEXT_FILE,
            "file:///{path}.md" to "file:///.md",
            "a://{x}/b/{y}" to "a://1/c/2",
            VIEW to "a://x?other=1",
            VIEW to "a://x?view=1&view=2",
            VIEW to "a://xy",
            "a://{+path}" to "a://" + "x".repeat(ContributionLimits.MAX_URI_LENGTH),
        )

        cases.forEach { [template, uri] ->
            matched(template, uri).shouldBeNull()
        }
    }

    test("refuses templates it could not read back") {
        val tooMany = List(ContributionLimits.MAX_PARAMETERS + 1) { index -> "v$index" }
        val refused = listOf(
            "",
            "file:///fixed",
            "a://{",
            "a://}",
            "a://}{x}",
            "a://{x",
            "a://{}",
            "a://{+}",
            "a://{x}{y}",
            "a://{x}{+y}",
            "a://{x}/{x}",
            "a://{x,y}",
            "a://{#x}",
            "a://{.x}",
            "a://{;x}",
            "a://{&x}",
            "a://{x*}",
            "a://{x:3}",
            "a://{x-y}",
            "a://{x[}",
            "a://{x`}",
            "a://{x~}",
            "a://{x..y}",
            "a://{?x}/y",
            "a://{?x,}",
            "a://{?${tooMany.joinToString(",")}}",
        )

        refused.filter { template -> UriTemplate.parseOrNull(template) != null } shouldContainExactly emptyList()
    }
})

private fun matched(template: String, uri: String): Map<String, String>? {
    val parsed = UriTemplate.parseOrNull(template).shouldNotBeNull()
    return parsed.match(uri)
}
