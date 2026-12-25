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

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.ChannelLimits
import com.davils.kapi.runtime.server.internal.BrokenQueries
import com.davils.kapi.runtime.server.internal.ChannelGate
import com.davils.kapi.runtime.server.internal.ChannelRunner
import com.davils.kapi.runtime.server.internal.Exchange
import com.davils.kapi.runtime.server.internal.NoUpgradeSelector
import com.davils.kapi.runtime.server.internal.UpgradeSelector
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.Routes
import io.ktor.http.HttpMethod
import io.ktor.server.application.plugin
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import kotlinx.coroutines.channels.Channel

private const val UNBOUNDED_FRAMES: String =
    "The WebSockets plugin reads frames larger than the maxFrameBytes of the channel; lower its maxFrameSize"

private const val UNBOUNDED_QUEUES: String =
    "The WebSockets plugin queues frames without a limit, so one client could fill the memory of the server; bound " +
        "both queues, such as install(WebSockets) { channels { incoming = bounded(16); outgoing = bounded(16) } }"

private const val EXTENDED: String =
    "The WebSockets plugin has extensions, which unpack a message before the limits of the channel apply; remove " +
        "them, or limit what they unpack and set isExtensionAllowed in the limits of the channel"

private fun requireBounded(sockets: WebSockets, limits: ChannelLimits) {
    val queues = listOf(sockets.channelsConfig.incoming, sockets.channelsConfig.outgoing)
    require(sockets.maxFrameSize <= limits.maxFrameBytes) { UNBOUNDED_FRAMES }
    require(queues.none { queue -> queue.capacity == Channel.UNLIMITED }) { UNBOUNDED_QUEUES }
    require(limits.isExtensionAllowed || sockets.extensionsConfig.build().isEmpty()) { EXTENDED }
}

/**
 * Serves every operation and channel of [routes] below this route, such as `routing { mount(PetsRoutes(service)) }`.
 *
 * @receiver the route to mount below.
 * @param routes the generated route class.
 * @throws io.ktor.server.application.MissingApplicationPluginException if [Kapi] is not installed, or `WebSockets`
 * of Ktor is not installed and [routes] has channels.
 * @throws IllegalArgumentException if [routes] has channels and the `WebSockets` plugin is not bounded as [channel]
 * needs it.
 * @since 1.0.0
 */
public fun Route.mount(routes: Routes) {
    routes.operations.forEach { operation -> operation(operation) }
    routes.channels.forEach { endpoint -> channel(endpoint) }
}

/**
 * Serves [operation] on its method and path template below this route.
 *
 * The method may be any token, such as `QUERY` or a method of the `additionalOperations` of OpenAPI 3.2.
 *
 * @receiver the route to mount below.
 * @param operation the operation.
 * @throws io.ktor.server.application.MissingApplicationPluginException if [Kapi] is not installed.
 * @since 1.0.0
 */
public fun Route.operation(operation: Operation) {
    val exchange = Exchange(application.plugin(Kapi), operation)
    val route = operation.route.below(parent = this, method = HttpMethod.parse(operation.method))
    route.handle { exchange.serve(call) }
    BrokenQueries.answered(route, exchange.broken)
}

/**
 * Serves the WebSocket channel [endpoint] on its path below this route, as a `GET` that upgrades. A `GET` operation on
 * the same path serves the requests that ask for no upgrade; without one they are refused with 426.
 *
 * @receiver the route to mount below.
 * @param endpoint the channel.
 * Ktor reads the first frames of a session before a limit set on the session applies, so the `WebSockets` plugin
 * itself must read no frame larger than [ChannelEndpoint.limits] allows, such as
 * the one below. Its queues must be bounded as well, since Ktor reads a connection whether the handler takes the
 * messages or not: with bounded queues a slow handler holds back its client and a slow client holds back the handler.
 * An extension of the plugin is refused unless [ChannelLimits.isExtensionAllowed] is set.
 *
 * ```kotlin
 * install(WebSockets) {
 *     maxFrameSize = 65_536
 *     channels {
 *         incoming = bounded(16)
 *         outgoing = bounded(16)
 *     }
 * }
 * ```
 *
 * @throws io.ktor.server.application.MissingApplicationPluginException if [Kapi] or `WebSockets` of Ktor is not
 * installed.
 * @throws IllegalArgumentException if the `maxFrameSize` of the `WebSockets` plugin is larger than the
 * `maxFrameBytes` of [endpoint], if one of its queues is unlimited or if it has extensions the endpoint does not allow.
 * @since 1.0.0
 */
public fun Route.channel(endpoint: ChannelEndpoint<*, *>) {
    val sockets = application.plugin(WebSockets)
    requireBounded(sockets, endpoint.limits)
    val runner = runnerOf(application.plugin(Kapi), endpoint)
    with(endpoint.route.below(parent = this, method = HttpMethod.Get)) {
        val upgrades = createChild(UpgradeSelector)
        upgrades.install(ChannelGate) { admit = runner::admit }
        endpoint.protocols.ifEmpty { listOf(null) }.forEach { protocol ->
            upgrades.webSocket(protocol) { runner.run(this, protocol) }
        }
        upgrades.handle { runner.refuseProtocol(call) }
        val others = createChild(NoUpgradeSelector)
        others.handle { runner.admit(call) }
        listOf(upgrades, others).forEach { route -> BrokenQueries.answered(route, runner.broken) }
    }
}

private fun <Receive : Any, Send : Any> runnerOf(
    server: ApiServer,
    endpoint: ChannelEndpoint<Receive, Send>,
): ChannelRunner<Receive, Send> = ChannelRunner(server, endpoint)
