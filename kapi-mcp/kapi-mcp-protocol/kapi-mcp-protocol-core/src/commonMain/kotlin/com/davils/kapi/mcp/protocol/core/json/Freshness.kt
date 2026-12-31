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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * How long an answer may be kept, and for whom. Immutable.
 *
 * @property timeToLive how long, zero for an answer that may not be kept.
 * @property isShared whether everyone gets the same answer; otherwise it belongs to who asked.
 * @since 2.3.0
 */
@DavilsInternal
public class Freshness(public val timeToLive: Duration, public val isShared: Boolean) {
    override fun equals(other: Any?): Boolean =
        other is Freshness && timeToLive == other.timeToLive && isShared == other.isShared

    override fun hashCode(): Int = listOf(timeToLive, isShared).hashCode()

    override fun toString(): String = "Freshness($timeToLive, isShared=$isShared)"

    /**
     * Reads what an answer says about itself.
     *
     * @since 2.3.0
     */
    @DavilsInternal
    public companion object {
        /**
         * Reads it. An answer that says nothing, or nonsense, may not be kept and belongs to who asked.
         *
         * @param json the result.
         * @return how long it may be kept.
         * @since 2.3.0
         */
        public fun of(json: JsonObject): Freshness = Freshness(
            timeToLive = Reading.countIn(json, "ttlMs")?.milliseconds ?: Duration.ZERO,
            isShared = Reading.textOrNull(json, "cacheScope") == "public",
        )
    }
}
