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

package com.davils.kapi.mcp.protocol.core.internal

internal object Rpc {
    const val PROTOCOL: String = "jsonrpc"
    const val PROTOCOL_VERSION: String = "2.0"
    const val ID: String = "id"
    const val METHOD: String = "method"
    const val PARAMS: String = "params"
    const val RESULT: String = "result"
    const val ERROR: String = "error"
    const val CODE: String = "code"
    const val DATA: String = "data"
}
