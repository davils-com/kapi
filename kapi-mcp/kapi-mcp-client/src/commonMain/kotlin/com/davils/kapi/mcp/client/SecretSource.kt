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

package com.davils.kapi.mcp.client

import com.davils.kapi.runtime.core.security.Secret

/**
 * Where an application keeps its secrets, such as a vault.
 *
 * @since 2.3.0
 */
public fun interface SecretSource {
    /**
     * Returns the value of a secret. It is asked before every request, so a changed value takes effect at once.
     *
     * @param name the name of the secret, as the description of the server has it.
     * @return the value, or `null` if there is none.
     * @since 2.3.0
     */
    public suspend fun secret(name: String): Secret?
}
