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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.form.FormFailure
import com.davils.kapi.runtime.core.codec.form.FormUrlEncoding
import com.davils.kapi.runtime.core.codec.form.formLimits
import com.davils.kapi.runtime.core.problem.ProblemViolation
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.request.Peer
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.outcome.Outcome

private const val QUERY: String = "query"

internal class RequestAssembler(private val context: ServerContext) {
    private val limits = context.limits

    fun read(line: RequestLine, path: PathValues, headers: Headers, peer: Peer, body: BodySource): RequestRead =
        pathRefusal(path) ?: when (val decoded = queryOf(line.rawQuery)) {
            is Outcome.Failure -> {
                refused(listOf(violationOf(decoded.failure)))
            }

            is Outcome.Success -> {
                RequestRead.Read(
                    Request(
                        line = line,
                        pathValues = path,
                        query = decoded.value,
                        headers = headers,
                        peer = peer,
                        principal = null,
                        body = body,
                        context = context,
                        state = RequestState(),
                    ),
                )
            }
        }

    fun queryOf(rawQuery: String?): Outcome<List<Pair<String, String>>, FormFailure> {
        val bounds = formLimits {
            maxLength = limits.maxQueryLength
            maxFields = limits.maxQueryParameters
            maxFieldLength = limits.maxQueryLength
        }
        return FormUrlEncoding.decode(rawQuery.orEmpty(), bounds)
    }

    private fun pathRefusal(path: PathValues): RequestRead.Refused? =
        path.violations.takeIf { violations -> violations.isNotEmpty() }?.let(::refused)

    private fun refused(violations: List<ProblemViolation>): RequestRead.Refused = RequestRead.Refused(
        reply = context.problems.invalid(violations),
        code = ServerCodes.INVALID,
        violations = violations.size,
    )

    private fun violationOf(failure: FormFailure): ProblemViolation {
        val message = "has more than ${limits.maxQueryParameters} fields".takeIf {
            failure == FormFailure.TooManyFields
        }
        return ProblemViolation(
            path = QUERY,
            code = ServerCodes.MALFORMED,
            message = message ?: "is no percent-encoded UTF-8",
        )
    }
}
