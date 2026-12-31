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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.mapFailure
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val RESULT_TYPE: String = "resultType"

private const val COMPLETE: String = "complete"

private const val INPUT_REQUIRED: String = "input_required"

private const val UNKNOWN: String = "The answer is of a type the protocol does not have"

internal object Replies {
    fun <T : Any> read(json: JsonObject, reader: (JsonObject) -> Outcome<T, String>): Outcome<T, RemoteFailure> {
        val isUnnamed = RESULT_TYPE !in json
        val name = textIn(json, RESULT_TYPE)
        val failure = RemoteFailure.Unsupported.takeIf { name == INPUT_REQUIRED }
            ?: RemoteFailure.Malformed(UNKNOWN).takeUnless { isUnnamed || name == COMPLETE }
        return failure?.let { found -> Outcome.Failure(found) } ?: reader(json).mapFailure(RemoteFailure::Malformed)
    }

    fun textIn(json: JsonObject, name: String): String? =
        (json[name] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
}
