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

import com.davils.kore.core.failure.attempted
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.PipelineCall
import io.ktor.server.application.pluginOrNull
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingNode
import io.ktor.server.routing.RoutingResolveContext
import io.ktor.server.routing.RoutingRoot
import io.ktor.util.AttributeKey

internal object BrokenQueries {
    private val key: AttributeKey<QueryAnswer> = AttributeKey("kapi.query")

    fun answered(route: Route, answer: QueryAnswer) {
        val node = route as? RoutingNode ?: return
        node.attributes.computeIfAbsent(key) { answer }
    }

    fun install(application: Application) {
        application.intercept(ApplicationCallPipeline.Plugins) {
            val failure = attempted { proceed() }.exceptionOrNull()
            failure?.let { found -> answered(context, found) }
        }
    }

    private suspend fun answered(call: PipelineCall, failure: Throwable) {
        val answer = (failure as? BadRequestException)?.let { answerOf(call.application, call) }
        if (answer == null || !answer.refuses(call)) throw failure
        answer.serve(call)
    }

    private suspend fun answerOf(application: Application, call: PipelineCall): QueryAnswer? {
        val routing = application.pluginOrNull(RoutingRoot) ?: return null
        val resolved = attempted { RoutingResolveContext(routing, call, emptyList()).resolve() }.getOrNull()
        val routes = generateSequence(resolved?.route) { route -> route.parent }
        return routes.firstNotNullOfOrNull { route -> route.attributes.getOrNull(key) }
    }
}
