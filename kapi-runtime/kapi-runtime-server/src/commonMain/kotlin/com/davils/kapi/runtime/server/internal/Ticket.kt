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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.admission.AdmissionPermit
import com.davils.kore.core.failure.isolated
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration

internal class Ticket(val departure: Departure = Departure()) {
    val request: Place = Place()

    val stream: Place = Place()

    private val permit: AtomicReference<AdmissionPermit?> = AtomicReference(null)

    private val handler: AtomicReference<Duration> = AtomicReference(Duration.ZERO)

    fun hold(admitted: AdmissionPermit) {
        permit.store(admitted)
    }

    fun handled(duration: Duration) {
        handler.store(duration.coerceAtLeast(Duration.ZERO))
    }

    fun complete(status: Int) {
        val held = permit.exchange(null) ?: return
        isolated { held.complete(handler.load(), status) }
    }

    fun release() {
        val held = permit.exchange(null) ?: return
        isolated { held.release() }
    }

    fun leave() {
        release()
        request.leave()
        stream.leave()
    }
}
