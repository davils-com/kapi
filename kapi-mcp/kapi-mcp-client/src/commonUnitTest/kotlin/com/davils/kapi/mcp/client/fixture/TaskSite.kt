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

import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonObject

internal const val GET: String = "tasks/get"

internal const val UPDATE: String = "tasks/update"

internal const val CANCEL: String = "tasks/cancel"

internal const val WORKING: String = "working"

internal class TaskSite(first: String = noted(WORKING), vararg notes: String) {
    val polled: CompletableDeferred<Unit> = CompletableDeferred()

    val site: Site = Site.modern {
        on(CALL) { asked -> asked.result(created(first)) }
        on(GET) { asked ->
            polled.complete(Unit)
            val round = count(GET) - 1
            asked.result(notes.getOrNull(round) ?: noted(WORKING))
        }
        on(UPDATE) { asked -> asked.result(EMPTY) }
        on(CANCEL) { asked -> asked.result(EMPTY) }
    }

    val updates: List<JsonObject?> get() =
        site.asked.filter { asked -> asked.method == UPDATE }.map { asked -> asked.answers() }

    companion object {
        const val EMPTY: String = """{"resultType":"complete"}"""

        fun noted(status: String, more: String = ""): String =
            """{"resultType":"complete","taskId":"t-1","status":"$status","createdAt":"2026-12-31T10:00:00Z",""" +
                """"lastUpdatedAt":"2026-12-31T10:00:00Z","ttlMs":60000,"pollIntervalMs":0$more}"""

        fun asked(questions: String): String = noted(
            status = "input_required",
            more = ""","inputRequests":{$questions}""",
        )

        private fun created(note: String): String =
            note.replaceFirst(oldValue = """"resultType":"complete"""", newValue = """"resultType":"task"""")
    }
}
