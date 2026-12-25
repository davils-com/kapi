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

package com.davils.kapi.runtime.client.call

import com.davils.kapi.runtime.client.internal.FieldText
import kotlinx.serialization.SerializationException

private const val METHOD: String = "method"

private const val BODY: String = "body"

/**
 * Builds the call of the operation [operation] with the method [method].
 *
 * @param operation the `operationId`, which names the call in telemetry.
 * @param method the method, such as `GET`, sent exactly as written: methods are case-sensitive (RFC 9110 §9.1), so
 * `purge` and `PURGE` are different methods and the standard methods are written in upper case. A method that is no
 * token of RFC 9110 refuses the call with [CallFailure.ParameterRefused] for `method`.
 * @param configure adds the path, the parameters, the content and the security requirement.
 * @return the call; one that cannot be sent safely carries its [Call.refusal]. A value that JSON cannot hold, such as
 * `NaN`, refuses it with [CallFailure.ParameterRefused] for `body`.
 * @since 1.0.0
 */
public fun apiCall(operation: String, method: String, configure: CallBuilder.() -> Unit = {}): Call {
    val builder = CallBuilder(operation = operation, method = method)
    if (!FieldText.isToken(method)) builder.refuse(CallFailure.ParameterRefused(METHOD))
    return builder.configured(configure)
}

internal fun CallBuilder.configured(configure: CallBuilder.() -> Unit): Call {
    try {
        configure()
    } catch (_: SerializationException) {
        refuse(CallFailure.ParameterRefused(BODY))
    }
    return build()
}
