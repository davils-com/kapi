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

import com.davils.kapi.runtime.server.request.Request
import com.davils.kontinuity.cache.Cache
import com.davils.kontinuity.cache.cache
import com.davils.kontinuity.ratelimiter.RateLimiterConfig
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeSource

private const val CACHE_NAME: String = "kapi-server-failed-attempts"

private const val MOST_ADDRESSES: Int = 10_000

private val LONGEST_WAIT: Duration = 1.hours

internal class FailedAttempts(
    config: RateLimiterConfig,
    private val clock: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    private val most: Int = config.limitForPeriod

    private val interval: Duration = config.limitRefreshPeriod / most

    private val longest: Duration = maxOf(a = LONGEST_WAIT, b = config.limitRefreshPeriod)

    private val debts: Cache<String, AttemptDebt> = cache(name = CACHE_NAME) {
        maximumSize = MOST_ADDRESSES
        expireAfterAccess = longest + config.limitRefreshPeriod
    }

    fun waitOf(request: Request): Duration? {
        val debt = debts[CallerKeys.addressOf(request)] ?: return null
        val wait = debt.owed() - interval * (most - 1)
        return wait.takeIf(Duration::isPositive)
    }

    fun count(request: Request) {
        val key = CallerKeys.addressOf(request)
        val fresh = AttemptDebt(clock)
        val debt = debts.putIfAbsent(key, fresh) ?: fresh
        debt.add(interval, most = interval * (most - 1) + longest)
    }
}
