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

import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

internal class RequestState {
    private val negotiated = AtomicBoolean(false)

    private val refused = AtomicBoolean(false)

    private val handled = AtomicBoolean(false)

    private val releases = AtomicReference<List<suspend () -> Unit>>(emptyList())

    val isNegotiated: Boolean get() = negotiated.load()

    val isRefused: Boolean get() = refused.load()

    val isHandled: Boolean get() = handled.load()

    fun handled() {
        handled.store(true)
    }

    fun releasing(release: suspend () -> Unit) {
        releases.update { found -> found + release }
    }

    suspend fun release() {
        releases.exchange(emptyList()).forEach { release -> release() }
    }

    fun refused() {
        refused.store(true)
    }

    fun negotiated() {
        negotiated.store(true)
    }
}
