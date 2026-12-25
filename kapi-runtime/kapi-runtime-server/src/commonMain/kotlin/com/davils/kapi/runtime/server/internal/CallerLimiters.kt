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

package com.davils.kapi.runtime.server.internal

import com.davils.kontinuity.core.Environment
import com.davils.kontinuity.ratelimiter.KeyedRateLimiter
import com.davils.kontinuity.ratelimiter.RateLimiterConfig
import com.davils.kontinuity.ratelimiter.keyedRateLimiter
import kotlin.time.Duration

internal object CallerLimiters {
    fun of(
        name: String,
        config: RateLimiterConfig,
        environment: Environment,
        mostCallers: Int = KeyedRateLimiter.DEFAULT_MAX_KEYS,
    ): KeyedRateLimiter<String> = keyedRateLimiter(
        name = name,
        maxKeys = mostCallers,
        idleTimeout = config.limitRefreshPeriod,
        environment = environment,
    ) {
        limitForPeriod = config.limitForPeriod
        limitRefreshPeriod = config.limitRefreshPeriod
        timeout = Duration.ZERO
        algorithm = config.algorithm
    }
}
