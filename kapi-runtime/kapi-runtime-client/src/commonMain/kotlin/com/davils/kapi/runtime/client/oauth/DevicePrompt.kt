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

package com.davils.kapi.runtime.client.oauth

/**
 * Shows the user what to do to authorize a device, by the device authorization grant of RFC 8628.
 *
 * The prompt is foreign code: the token source runs it inside `attempted` of Kore, and a failure leaves it without a
 * token. It returns at once; the token source then polls the token endpoint in the scope of the `HttpClient`, with the
 * context of the coroutine that asks for a token.
 *
 * @since 1.0.0
 */
public fun interface DevicePrompt {
    /**
     * Shows [authorization] to the user.
     *
     * @param authorization the code and where to enter it.
     * @since 1.0.0
     */
    public suspend fun show(authorization: DeviceAuthorization)
}
