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

package com.davils.kapi.runtime.server.fixture

import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.BodyRefusedException
import com.davils.kapi.runtime.server.request.Input
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CompletableDeferred
import kotlinx.io.bytestring.decodeToString

private const val WHOLE: String = "whole"

private const val OTHER: String = "another refusal"

private const val CANCELLED: String = "cancelled"

internal class BodyProbe(private val read: suspend (Input) -> Any?) {
    val started: CompletableDeferred<Unit> = CompletableDeferred()

    val outcome: CompletableDeferred<String> = CompletableDeferred()

    val operation: Operation = Operation(name = "probe", method = "POST", path = PROBE) { request ->
        started.complete(Unit)
        try {
            val answered = attempted { answer(request.input()) }
            outcome.complete(answered.fold(onSuccess = { [name, _] -> name }, onFailure = ::codeOf))
            answered.getOrThrow().second
        } finally {
            outcome.complete(CANCELLED)
        }
    }

    private suspend fun answer(input: Input): Pair<String, Reply> {
        val _ = read(input)
        if (input.isValid) return WHOLE to reply(HttpStatus.OK)
        val refusal = input.refused()
        val content = (refusal.body as? ReplyBody.Bytes)?.content
        val text = content?.decodeToString().orEmpty()
        val isIncomplete = ServerCodes.INCOMPLETE in text
        return (ServerCodes.INCOMPLETE.takeIf { isIncomplete } ?: OTHER) to refusal
    }

    private fun codeOf(failure: Throwable): String =
        (failure as? BodyRefusedException)?.code ?: failure::class.java.name
}
