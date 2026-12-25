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
import com.davils.kapi.runtime.core.path.PathTemplate
import com.davils.kapi.runtime.core.problem.ProblemViolation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.request.Place
import com.davils.kore.core.annotation.DavilsInternal
import io.ktor.http.HttpMethod
import io.ktor.server.application.ApplicationCall
import io.ktor.server.routing.HttpMethodRouteSelector
import io.ktor.server.routing.Route
import io.ktor.server.routing.TrailingSlashRouteSelector

private const val NOT_ENCODED: String = "is no percent-encoded UTF-8"

private const val MISSING: String = "is required"

internal class PathRoute(private val template: PathTemplate) {
    fun below(parent: Route, method: HttpMethod): Route {
        val nested = template.segments.fold(parent) { route, segment ->
            route.createChild(PathSegmentSelector(segment))
        }
        val ended = nested.takeUnless { template.hasTrailingSlash } ?: nested.createChild(TrailingSlashRouteSelector)
        return ended.createChild(HttpMethodRouteSelector(method))
    }

    fun valuesOf(call: ApplicationCall): PathValues {
        val matched = template.matchEnd(RawPath.of(call).text) ?: return missing()
        val values = matched.distinctBy { [name, _] -> name }
        val texts = values.map { [name, value] -> name to PathSegments.decodeOrNull(value) }
        val malformed = texts.filter { [_, text] -> text == null }
        return PathValues(
            raw = values.toMap(),
            decoded = texts.mapNotNull { [name, text] -> text?.let { found -> name to found } }.toMap(),
            violations = malformed.map { [name, _] ->
                violation(name = name, code = ServerCodes.MALFORMED, message = NOT_ENCODED)
            },
        )
    }

    private fun missing(): PathValues {
        val names = template.segments.flatMap(PathSegment::names)
        val violations = names.map { name -> violation(name = name, code = ServerCodes.REQUIRED, message = MISSING) }
        return PathValues(violations = violations)
    }

    private fun violation(name: String, code: String, message: String): ProblemViolation =
        ProblemViolation(path = Place.Path.label + "." + name, code = code, message = message)
}
