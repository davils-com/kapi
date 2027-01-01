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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kapi.mcp.server.fixture.CALLING
import com.davils.kapi.mcp.server.fixture.Waiting
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

private fun runOf(waiting: Waiting): SingleRun {
    val catalog = catalogOf(toolsOf(waiting))
    val methods = Methods(catalog, profile, CoroutineScope(EmptyCoroutineContext))
    val read = MessageReader(Codecs.Default).read(CALLING.toString()) as Outcome.Success
    val request = read.value as Message.Request
    return SingleRun(request) { outlet ->
        Conversation(
            introduction = Introductions(catalog, profile, Versions(hasHandshakes = false)).brief,
            service = { asked, client -> methods.serve(asked, client, Flight(null, EmptyCoroutineContext)) },
            outlet = outlet,
        )
    }
}

class SingleRunTest : FunSpec({
    val scope = CoroutineScope(EmptyCoroutineContext)
    afterSpec { scope.cancel() }

    test("a run nobody takes up ends") {
        val waiting = Waiting()
        val run = runOf(waiting)
        run.start()
        waiting.started.await()
        run.next(1.milliseconds).shouldBeNull()
        val _ = run.handOver(first = null, scope = scope, patience = 1.milliseconds)
        waiting.cancelled.await()
    }

    test("a run ends with the server") {
        val waiting = Waiting()
        val run = runOf(waiting)
        run.start()
        waiting.started.await()
        val server = CoroutineScope(EmptyCoroutineContext)
        val _ = run.handOver(first = null, scope = server, patience = 1.minutes)
        server.cancel()
        waiting.cancelled.await()
    }

    test("a run somebody takes up goes on") {
        val waiting = Waiting()
        val run = runOf(waiting)
        run.start()
        waiting.started.await()
        val messages = run.handOver(first = null, scope = scope, patience = 1.minutes)
        run.leave()
        waiting.released.complete(Unit)
        messages.toList().single().isAnswer shouldBe true
    }
})
