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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.path.PathSegment
import com.davils.kapi.runtime.core.path.PathSegments
import com.davils.kore.core.annotation.DavilsInternal
import io.ktor.http.parameters
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext

private const val WIDEST: Double = RouteSelectorEvaluation.qualityPathParameter

private const val CLOSEST: Double = RouteSelectorEvaluation.qualityParameterWithPrefixOrSuffix

private val qualities: Map<Int, Double> = mapOf(0 to WIDEST, Int.MAX_VALUE to RouteSelectorEvaluation.qualityConstant)

internal class PathSegmentSelector(private val segment: PathSegment) : RouteSelector() {
    private val quality: Double = qualities[segment.closeness]
        ?: (CLOSEST - (CLOSEST - WIDEST) / (segment.closeness + 1))

    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int): RouteSelectorEvaluation {
        val raw = RawPath.of(context.call).segments?.getOrNull(segmentIndex)
        val values = raw?.let(segment::match) ?: return RouteSelectorEvaluation.FailedPath
        val captured = parameters {
            values.forEach { [name, value] ->
                append(name = name, value = PathSegments.decodeOrNull(value) ?: value)
            }
        }
        return RouteSelectorEvaluation.Success(quality = quality, parameters = captured, segmentIncrement = 1)
    }

    override fun equals(other: Any?): Boolean = other is PathSegmentSelector && segment == other.segment

    override fun hashCode(): Int = segment.hashCode()

    override fun toString(): String = segment.text
}
