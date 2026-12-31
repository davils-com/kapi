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

package com.davils.kapi.mcp.client.fixture

private const val MORE: String = """"ttlMs":60000,"cacheScope":"private""""

private const val INTERNAL: Int = -32_603

internal class Shop(private val refusal: Int = INTERNAL) {
    var tools: List<String> = listOf("a")

    var failures: Int = 0

    fun answer(asked: Asked): String? {
        val listed = lists[asked.method]?.let { members ->
            asked.result("""{"resultType":"complete",$members,$MORE}""")
        }
        return listed?.body ?: toolsIn(asked).takeIf { asked.method == LIST } ?: Program.answerOf(asked)
    }

    private fun toolsIn(asked: Asked): String {
        failures -= 1
        val found = tools.joinToString(",") { name -> toolOf(name) }
        val refused = asked.refusal(refusal).body.takeIf { failures >= 0 }
        return refused ?: asked.result("""{"resultType":"complete","tools":[$found],$MORE}""").body
    }

    companion object {
        const val NOTE: String = "note://a"

        private val lists: Map<String, String> = mapOf(
            LIST_PROMPTS to """"prompts":[]""",
            "resources/templates/list" to """"resourceTemplates":[]""",
            "resources/list" to """"resources":[{"uri":"$NOTE","name":"a"}]""",
        )
    }
}
