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

import com.davils.kapi.runtime.core.log.LogWriter
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.operation.RateLimitKey
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val LOGGER: String = "server"

private const val OPERATION: String = "kapi.operation"

private const val STATUS: String = "http.response.status_code"

private const val CODE: String = "kapi.problem.code"

private const val KEY: String = "kapi.rate_limit.key"

private const val VIOLATIONS: String = "kapi.violations"

private const val FAILURE: String = "error.type"

private const val REQUEST_BYTES: String = "kapi.limit.request_bytes"

private const val CONTENT_BYTES: String = "kapi.limit.content_bytes"

private const val UNNAMED: String = "unknown"

internal class ServerLog(logger: Logger) {
    private val writer: LogWriter = LogWriter(logger, LOGGER)

    private val occurrences: OccurrenceTable = OccurrenceTable()

    fun capped(requestBytes: Long, contentBytes: Int) {
        writer.write(LogLevel.Warn) {
            field(name = REQUEST_BYTES, value = requestBytes)
            field(name = CONTENT_BYTES, value = contentBytes)
            "The codecs read fewer bytes than the server accepts; raise maxContentBytes for larger bodies of a codec."
        }
    }

    fun notAdmitted(operation: String, status: Int) {
        writer.repeated(occurrences.of("admission", operation), LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            field(name = STATUS, value = status)
            "The admission of the server refused a request."
        }
    }

    fun rateLimited(operation: String, key: RateLimitKey) {
        writer.repeated(occurrences.of("limit", operation, key.name), LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            field(name = KEY, value = key.name)
            "A rate limit of the server refused a request."
        }
    }

    fun locked(operation: String) {
        writer.repeated(occurrences.of("lock", operation), LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            "The server refused a request because too many credentials of its address failed."
        }
    }

    fun overloaded(operation: String) {
        writer.repeated(occurrences.of("overload", operation), LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            "The server refused a request because it serves as many as it may at once."
        }
    }

    fun unauthenticated(operation: String, isForbidden: Boolean) {
        writer.repeated(occurrences.of("caller", operation, statusOf(isForbidden).toString()), LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            field(name = STATUS, value = statusOf(isForbidden))
            "The server refused a request whose caller it could not authorize."
        }
    }

    fun invalid(operation: String, status: Int, code: String, violations: Int) {
        writer.repeated(occurrences.of("request", operation, code), LogLevel.Info) {
            field(name = OPERATION, value = operation)
            field(name = STATUS, value = status)
            field(name = CODE, value = code)
            field(name = VIOLATIONS, value = violations)
            "The server refused a request that is not what the document declares."
        }
    }

    fun failed(operation: String, failure: Throwable) {
        val type = failure::class.simpleName ?: UNNAMED
        writer.repeated(occurrences.of("failure", operation, type), LogLevel.Error) {
            field(name = OPERATION, value = operation)
            field(name = FAILURE, value = type)
            "A handler of the server failed unexpectedly."
        }
    }

    fun uncheckable(operation: String, failure: Throwable) {
        val type = failure::class.simpleName ?: UNNAMED
        writer.repeated(occurrences.of("outage", operation, type), LogLevel.Error) {
            field(name = OPERATION, value = operation)
            field(name = FAILURE, value = type)
            "The server could not check the credentials of a request."
        }
    }

    fun left(operation: String) {
        writer.repeated(occurrences.of("departure", operation), LogLevel.Info) {
            field(name = OPERATION, value = operation)
            "A client left before the server had written the whole reply."
        }
    }

    fun idled(operation: String) {
        writer.repeated(occurrences.of("idle", operation), LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            "The server ended a stream that wrote nothing for too long."
        }
    }

    private fun statusOf(isForbidden: Boolean): Int {
        if (isForbidden) return HttpStatus.FORBIDDEN
        return HttpStatus.UNAUTHORIZED
    }
}
