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

import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kore.core.annotation.DavilsInternal

internal data class Refusal(
    val failure: ProtocolFailure,
    val status: Int = HttpStatus.BAD_REQUEST,
    val headers: List<Pair<String, String>> = emptyList(),
) {
    companion object {
        fun request(
            message: String,
            status: Int = HttpStatus.BAD_REQUEST,
            headers: List<Pair<String, String>> = emptyList(),
        ): Refusal = Refusal(ProtocolFailure(ErrorCodes.INVALID_REQUEST, message), status, headers)
    }
}
