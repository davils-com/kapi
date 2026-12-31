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

import com.davils.kapi.mcp.operation.OperationCaller
import com.davils.kapi.mcp.server.operation.LocalCallerSettings
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.WrittenCall
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.local.LocalFailure
import com.davils.kapi.runtime.server.local.LocalReply
import com.davils.kapi.runtime.server.local.LocalRequest
import com.davils.kapi.runtime.server.local.LocalRoutes
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome

internal class LocalCaller(server: ApiServer, routes: Routes, settings: LocalCallerSettings) : OperationCaller {
    private val served: LocalRoutes = LocalRoutes(server, routes, settings.schemes)

    private val maxBytes: Int = settings.maxAnswerBytes

    override suspend fun execute(call: Call): Exchange {
        val written = WrittenCall.ofOrNull(call) ?: return failed("The call has no body that can be kept")
        val request = LocalRequest(
            operation = call.operation,
            method = written.method,
            path = written.path,
            rawQuery = written.rawQuery,
            headers = written.headers,
            body = written.content,
        )
        return when (val served = served.serve(request, maxBytes)) {
            is Outcome.Success -> answered(served.value)
            is Outcome.Failure -> Exchange.Failed(failureOf(served.failure))
        }
    }

    private fun answered(reply: LocalReply): Exchange {
        val entries = reply.headers.groupBy(
            keySelector = { [name, _] -> name },
            valueTransform = { [_, value] -> value },
        )
        return Exchange.Answered(reply.status, headersOf(entries), reply.content)
    }

    private fun failureOf(failure: LocalFailure): CallFailure = when (failure) {
        LocalFailure.Unknown -> CallFailure.Rejected("The server has no such operation")
        LocalFailure.TooLarge -> CallFailure.TooLarge(maxBytes.toLong())
        LocalFailure.Broken -> CallFailure.Unreachable("The answer broke off")
    }

    private fun failed(reason: String): Exchange = Exchange.Failed(CallFailure.Rejected(reason))
}
