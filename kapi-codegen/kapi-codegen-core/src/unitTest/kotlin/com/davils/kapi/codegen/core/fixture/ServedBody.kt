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

package com.davils.kapi.codegen.core.fixture

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.problem.ProblemSerializer
import com.davils.kapi.runtime.core.problem.ProblemViolation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import com.davils.kapi.runtime.server.request.Request
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.Json

private const val NO_CONTENT: Int = 204

private const val BAD_REQUEST: Int = 400

internal class ServedBody(private val operation: Operation, private val mediaType: MediaType) {
    suspend fun reply(body: String): Reply {
        val request = Request.of(operation = operation.name, method = operation.method, path = operation.path) {
            body(mediaType, body.encodeToByteString())
        }
        return operation.handler(request)
    }

    suspend fun accepts(body: String): Boolean {
        val status = reply(body).status
        check(status == NO_CONTENT || status == BAD_REQUEST) { "${operation.name} answered $status to $body" }
        return status == NO_CONTENT
    }

    suspend fun violations(body: String): List<ProblemViolation> {
        val content = reply(body).body.shouldBeInstanceOf<ReplyBody.Bytes>().content
        return Json.decodeFromString(ProblemSerializer, content.decodeToString()).violations
    }
}
