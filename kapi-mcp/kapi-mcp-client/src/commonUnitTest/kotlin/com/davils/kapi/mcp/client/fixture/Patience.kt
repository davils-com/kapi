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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

internal val LONG: Duration = 2.minutes

internal fun ConnectionSettingsBuilder.waitLong() {
    timeout = LONG
    callTimeout = LONG
    probeTimeout = 1.minutes
    openTimeout = 1.minutes
}
