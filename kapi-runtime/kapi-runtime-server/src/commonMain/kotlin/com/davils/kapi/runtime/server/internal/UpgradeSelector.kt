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

import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext

private const val UPGRADE: String = "Upgrade"

private const val WEBSOCKET: String = "websocket"

internal object UpgradeSelector : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int): RouteSelectorEvaluation {
        val values = context.call.request.headers
            .getAll(UPGRADE)
            .orEmpty()
        val isUpgrade = values.any { value -> value.trim().equals(WEBSOCKET, ignoreCase = true) }
        return RouteSelectorEvaluation.Constant.takeIf { isUpgrade } ?: RouteSelectorEvaluation.FailedParameter
    }

    override fun toString(): String = "(upgrade to $WEBSOCKET)"
}
