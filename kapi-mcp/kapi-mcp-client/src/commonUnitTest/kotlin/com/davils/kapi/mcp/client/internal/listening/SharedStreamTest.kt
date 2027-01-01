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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.fixture.SharedLine
import com.davils.kapi.mcp.client.internal.Setback
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

private val refused: Setback = Setback(RemoteFailure.Unsupported)

private val cut: Setback = Setback(RemoteFailure.Unreachable("cut"), isPassing = true)

private suspend fun trying(block: suspend SharedLine.() -> Unit) {
    withTimeout(20.seconds) {
        coroutineScope {
            val line = SharedLine(this)
            line.block()
            line.stream.close()
        }
    }
}

class SharedStreamTest : FunSpec({
    test("whoever listens shares one stream, which ends with the last of them") {
        trying {
            val first = listener()
            val second = listener()
            began.value shouldBe 1
            first.cancelAndJoin()
            left.value shouldBe 0
            second.cancelAndJoin()
            left.first { count -> count == 1 }
            listener().cancelAndJoin()
            began.value shouldBe 2
        }
    }

    test("a stream that is held stays when nobody listens") {
        trying {
            stream.hold()
            listener().cancelAndJoin()
            left.value shouldBe 0
            began.value shouldBe 1
        }
    }

    test("a stream that broke is opened again, and who listened learns of it") {
        trying {
            stream.hold()
            val listening = listener()
            end(cut)
            listening.await() shouldBe cut
            began.first { count -> count == 2 }
            listener().cancelAndJoin()
            began.value shouldBe 2
        }
    }

    test("a stream the server refuses is not opened again until somebody listens") {
        trying {
            stream.hold()
            val listening = listener()
            end(refused)
            listening.await() shouldBe refused
            began.value shouldBe 1
            listener().cancelAndJoin()
            began.value shouldBe 2
        }
    }

    test("a stream that cannot be opened does not hold up who waits for it") {
        val asked = MutableStateFlow(0)
        val stream = SharedStream(SharedLine.settings()) { _ ->
            asked.update { count -> count + 1 }
            refused
        }
        stream.hold()
        stream.hear { error("It was never open") } shouldBe refused
        asked.value shouldBe 2
        stream.close()
    }
})
