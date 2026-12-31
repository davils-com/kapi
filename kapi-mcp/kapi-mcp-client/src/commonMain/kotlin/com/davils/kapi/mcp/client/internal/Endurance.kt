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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.internal.http.Setbacks
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kore.core.annotation.DavilsInternal

internal object Endurance {
    fun isTemporary(setback: Setback): Boolean =
        setback.isPassing || setback.isSessionLost || isTemporary(setback.failure)

    fun isTemporary(failure: RemoteFailure): Boolean = failure is RemoteFailure.Unreachable ||
        failure == RemoteFailure.TimedOut ||
        (failure is RemoteFailure.Refused && failure.code == ErrorCodes.INTERNAL) ||
        (failure is RemoteFailure.Rejected && Setbacks.isPassing(failure.status))
}
