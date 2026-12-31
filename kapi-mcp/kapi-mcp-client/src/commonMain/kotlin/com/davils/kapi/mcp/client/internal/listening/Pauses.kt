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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.listening.ListeningSettings
import com.davils.krypt.core.RandomSource
import kotlin.time.Duration

private const val SPREAD: Double = 510.0

private const val SHORTEST: Double = 0.5

private const val GROWTH: Int = 2

internal class Pauses(private val settings: ListeningSettings) {
    private var next: Duration = settings.minPause

    fun after(lived: Duration): Duration {
        if (lived > settings.maxPause) next = settings.minPause
        val pause = next
        next = (next * GROWTH).coerceAtMost(settings.maxPause)
        val chance = RandomSource.Secure.bytes(1).first()
        return pause * (SHORTEST + chance.toUByte().toInt() / SPREAD)
    }
}
