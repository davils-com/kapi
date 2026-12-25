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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.problem.Problem
import com.davils.kapi.runtime.core.problem.ProblemSerializer
import com.davils.kapi.runtime.core.problem.ProblemViolation
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.problem.ProblemSettings
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.bytestring.encodeToByteString
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.DurationUnit

private const val REQUEST_TIMEOUT: Int = 408

internal class ProblemReplies(private val codecs: Codecs, private val settings: ProblemSettings) {
    fun problem(
        status: Int,
        code: String,
        violations: List<ProblemViolation> = emptyList(),
        headers: List<Pair<String, String>> = emptyList(),
    ): Reply {
        val problem = Problem(
            type = settings.typeBase?.let { base -> base + code } ?: Problem.BLANK_TYPE,
            title = titleOf(status),
            status = status,
            code = code,
            violations = violations,
        )
        val text = JsonTrees.tolerant(codecs.json).encodeToString(ProblemSerializer, problem)
        val body = ReplyBody.Bytes(MediaType.ProblemJson, text.encodeToByteString())
        return Reply(status = status, headers = headers, body = body)
    }

    fun invalid(violations: List<ProblemViolation>): Reply =
        problem(status = HttpStatus.BAD_REQUEST, code = ServerCodes.INVALID, violations = violations)

    fun refused(admission: Admission.Refused): Reply {
        val status = HttpStatus.FORBIDDEN.takeIf { admission.isForbidden } ?: HttpStatus.UNAUTHORIZED
        val code = ServerCodes.FORBIDDEN.takeIf { admission.isForbidden } ?: ServerCodes.UNAUTHENTICATED
        val headers = admission.challenges.map { challenge -> WWW_AUTHENTICATE to challenge }
        return problem(status = status, code = code, headers = headers)
    }

    fun unverified(challenge: String): Reply = problem(
        status = HttpStatus.UNAUTHORIZED,
        code = ServerCodes.UNVERIFIED,
        headers = listOf(WWW_AUTHENTICATE to challenge),
    )

    fun limited(retryAfter: String): Reply = problem(
        status = HttpStatus.TOO_MANY_REQUESTS,
        code = ServerCodes.RATE_LIMITED,
        headers = listOf(RETRY_AFTER to retryAfter),
    )

    fun unavailable(retryAfter: String): Reply = problem(
        status = HttpStatus.SERVICE_UNAVAILABLE,
        code = ServerCodes.UNAVAILABLE,
        headers = listOf(RETRY_AFTER to retryAfter),
    )

    fun internal(): Reply = problem(status = HttpStatus.INTERNAL_SERVER_ERROR, code = ServerCodes.INTERNAL)

    private fun titleOf(status: Int): String = titles[status] ?: "The server could not answer"

    companion object {
        private const val WWW_AUTHENTICATE: String = "WWW-Authenticate"

        private const val RETRY_AFTER: String = "Retry-After"

        private val titles: Map<Int, String> = mapOf(
            HttpStatus.BAD_REQUEST to "The request is invalid",
            HttpStatus.UNAUTHORIZED to "The request carries no valid credentials",
            HttpStatus.FORBIDDEN to "The caller may not do this",
            HttpStatus.NOT_ACCEPTABLE to "No media type the client accepts can be sent",
            REQUEST_TIMEOUT to "The request took too long to arrive",
            HttpStatus.PRECONDITION_FAILED to "A precondition of the request failed",
            HttpStatus.CONTENT_TOO_LARGE to "The request is too large",
            HttpStatus.URI_TOO_LONG to "The URI of the request is too long",
            HttpStatus.UNSUPPORTED_MEDIA_TYPE to "The content of the request is not supported",
            HttpStatus.RANGE_NOT_SATISFIABLE to "No range of the request can be sent",
            HttpStatus.UPGRADE_REQUIRED to "The request must upgrade its protocol",
            HttpStatus.REQUEST_HEADER_FIELDS_TOO_LARGE to "The header fields of the request are too large",
        )

        fun secondsOf(wait: Duration): String {
            val seconds = ceil(wait.toDouble(DurationUnit.SECONDS)).toLong()
            return seconds.coerceAtLeast(1L).toString()
        }
    }
}
