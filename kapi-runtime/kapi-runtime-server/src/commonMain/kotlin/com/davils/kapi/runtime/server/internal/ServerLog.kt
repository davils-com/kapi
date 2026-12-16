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
import com.davils.kapi.runtime.core.log.Occurrences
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

private const val UNNAMED: String = "unknown"

internal class ServerLog(logger: Logger) {
    private val writer: LogWriter = LogWriter(logger, LOGGER)

    private val admissions: Occurrences = Occurrences()

    private val rateLimits: Occurrences = Occurrences()

    private val overloads: Occurrences = Occurrences()

    private val authentications: Occurrences = Occurrences()

    private val validations: Occurrences = Occurrences()

    private val failures: Occurrences = Occurrences()

    fun notAdmitted(operation: String, status: Int) {
        writer.repeated(admissions, LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            field(name = STATUS, value = status)
            "The admission of the server refused a request."
        }
    }

    fun rateLimited(operation: String, key: RateLimitKey) {
        writer.repeated(rateLimits, LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            field(name = KEY, value = key.name)
            "A rate limit of the server refused a request."
        }
    }

    fun overloaded(operation: String) {
        writer.repeated(overloads, LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            "The server refused a request because it serves as many as it may at once."
        }
    }

    fun unauthenticated(operation: String, isForbidden: Boolean) {
        writer.repeated(authentications, LogLevel.Warn) {
            field(name = OPERATION, value = operation)
            field(name = STATUS, value = statusOf(isForbidden))
            "The server refused a request whose caller it could not authorize."
        }
    }

    fun invalid(operation: String, status: Int, code: String, violations: Int) {
        writer.repeated(validations, LogLevel.Info) {
            field(name = OPERATION, value = operation)
            field(name = STATUS, value = status)
            field(name = CODE, value = code)
            field(name = VIOLATIONS, value = violations)
            "The server refused a request that is not what the document declares."
        }
    }

    fun failed(operation: String, failure: Throwable) {
        writer.repeated(failures, LogLevel.Error) {
            field(name = OPERATION, value = operation)
            field(name = FAILURE, value = failure::class.simpleName ?: UNNAMED)
            "A handler of the server failed unexpectedly."
        }
    }

    private fun statusOf(isForbidden: Boolean): Int {
        if (isForbidden) return HttpStatus.FORBIDDEN
        return HttpStatus.UNAUTHORIZED
    }
}
