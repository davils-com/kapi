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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.endpoint.EndpointSettings
import com.davils.kapi.mcp.server.endpoint.HandshakeMode
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren

internal class EndpointOperations(
    private val catalog: Catalog,
    profile: ServerProfile,
    private val settings: EndpointSettings,
) {
    private val doorman: Doorman = Doorman(settings)

    private val replies: Replies = Replies(settings.heartbeat)

    private val scope: CoroutineScope = CoroutineScope(settings.context + SupervisorJob(settings.context[Job]))

    private val methods: Methods = Methods(catalog, profile, scope)

    private val versions: Versions = Versions(hasHandshakes = settings.handshakes != HandshakeMode.Refused)

    private val introductions: Introductions = Introductions(catalog, profile, versions)

    private val runs: SingleRuns = SingleRuns(
        methods = methods,
        introductions = introductions,
        replies = replies,
        settings = settings,
        scope = scope,
    )

    private val handshakes: Handshakes = when (settings.handshakes) {
        HandshakeMode.Sessions -> SessionHandshakes(replies, versions, book())
        HandshakeMode.Stateless -> StatelessHandshakes(replies, versions, runs)
        HandshakeMode.Refused -> NoHandshakes(replies, versions)
    }

    private val inbox: Inbox = Inbox(
        settings = settings,
        replies = replies,
        preflight = Preflight(catalog, methods, versions),
        runs = runs,
        handshakes = handshakes,
    )

    val all: List<Operation> = listOfNotNull(
        operation(method = "POST", suffix = "", handler = inbox::take),
        operation(method = "GET", suffix = "Stream") { request -> streaming(request, handshakes::listen) },
        operation(method = "DELETE", suffix = "End") { request -> streaming(request, handshakes::end) },
        settings.resource?.let { found -> ResourceMetadata.operationOf("${settings.operation}Metadata", found) },
    )

    suspend fun close() {
        methods.subscriptions?.end()
        handshakes.close()
        scope.coroutineContext.cancelChildren()
    }

    private fun operation(method: String, suffix: String, handler: suspend (Request) -> Reply): Operation {
        val operation = Operation(
            name = settings.operation + suffix,
            method = method,
            path = settings.path,
            security = settings.security,
            rateLimit = settings.rateLimit,
            isStreaming = method != "DELETE",
        ) { request -> admitted(request, handler) }
        val resource = settings.resource ?: return operation
        return operation.withResourceMetadata(resource.metadataUrl)
    }

    private suspend fun admitted(request: Request, handler: suspend (Request) -> Reply): Reply {
        val refusal = doorman.refusalOf(request) ?: return handler(request)
        return replies.refused(refusal)
    }

    private suspend fun streaming(request: Request, handler: suspend (Request) -> Reply): Reply {
        val isStateless = request.headers[HeaderNames.VERSION] == ProtocolVersions.STATELESS
        return replies.refused(NoHandshakes.noStreams).takeIf { isStateless } ?: handler(request)
    }

    private fun book(): SessionBook = SessionBook(settings.sessions) { id, principal ->
        Session(
            id = id,
            owner = principal,
            methods = methods,
            introduction = introductions.of(principal),
            settings = settings,
            timeSource = catalog.settings.timeSource,
        )
    }
}
