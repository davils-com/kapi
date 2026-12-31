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

package com.davils.kapi.mcp.operation

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.Exchange

/**
 * Carries out the operation behind a tool.
 *
 * An `ApiClient` is one as `OperationCaller(client::execute)`: it calls the API with the credentials of that client.
 * The tools of an own API run inside the server instead, with the caller of the tool as the caller of the operation.
 * The token a caller of the tool presented never reaches a foreign API either way.
 *
 * An implementation is called at the same time by many calls.
 *
 * @since 2.3.0
 */
public fun interface OperationCaller {
    /**
     * Carries out [call].
     *
     * @param call the request of the operation, without a credential.
     * @return the answer, or why there is none.
     * @since 2.3.0
     */
    public suspend fun execute(call: Call): Exchange
}
