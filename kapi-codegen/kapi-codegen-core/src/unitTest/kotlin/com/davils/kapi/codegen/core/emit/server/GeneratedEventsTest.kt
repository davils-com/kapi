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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.fixture.ServedScenario
import com.davils.kapi.codegen.core.fixture.ServedScenarios
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private fun text(vararg lines: String): String = lines.joinToString("\n", postfix = "\n")

private const val RETRY: Long = 1_000L

private const val WHOLE: String = """{"event":"added","data":"hello\nworld","id":"7","retry":1000}"""

private fun shown(event: String, data: String, id: String, retry: Long): String =
    "PetstoreEvent(event=$event, data=$data, id=$id, retry=$retry)"

class GeneratedEventsTest : FunSpec({
    test("an item schema of an event stream is the event on the wire, and a schema its data") {
        val played = ServedScenarios.run(ServedScenario("events")) as? List<*>
        val added = shown(event = "added", data = """hello\nworld""", id = "7", retry = RETRY)

        played.orEmpty() shouldBe listOf(
            text("event: added", "id: 7", "retry: 1000", "data: hello", "data: world", "", "data: bye", ""),
            text("event: added", "data: x", "", "event: removed", "data: ", ""),
            text("data: $WHOLE", ""),
            shown(event = "added", data = "hello", id = "null", retry = RETRY) +
                "\n" +
                shown(event = "message", data = """a\nb""", id = "null", retry = RETRY),
            "$added\n" + shown(event = "message", data = "bye", id = "7", retry = RETRY),
            "PetstoreAdded(event=added, data=x)\nPetstoreRemoved(event=removed, data=)",
            added,
        )
    }
})
