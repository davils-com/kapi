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

package com.davils.kapi.runtime.client.oauth.fixture

import com.davils.kapi.runtime.core.security.RefreshingTokenSource
import com.davils.kapi.runtime.core.security.Secret

internal class Workload(
    private var current: String,
    private val next: () -> String? = { null },
) : RefreshingTokenSource {
    var asked: Int = 0

    override suspend fun token(): Secret {
        asked += 1
        return Secret(current)
    }

    override suspend fun refresh(rejected: Secret?): Boolean {
        val found = next()
        current = found ?: current
        return found != null
    }
}
