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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.internal.Offered
import com.davils.kapi.mcp.client.internal.Opened
import com.davils.kapi.mcp.client.internal.RemoteTool
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.client.internal.Wiring
import com.davils.kapi.mcp.client.internal.listening.Mirror
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import com.davils.kore.core.outcome.mapFailure
import com.davils.kore.core.validation.report.ValidationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.transform
import kotlinx.serialization.json.JsonObject

private val NOTHING: JsonObject = JsonObject(emptyMap())

/**
 * A connection to a server of the Model Context Protocol elsewhere. Made with [connection].
 *
 * The first question opens the connection, and a question after the server ended it opens it again. The connection
 * finds out which version of the protocol the server speaks, logs in when the server asks for it and the settings say
 * how, keeps what the server allows to keep, and asks again when an answer did not arrive and asking twice does no
 * harm. No question throws for something the server did; it fails with a [RemoteFailure].
 *
 * Everything the server says is the free choice of the server. What a model reads before it decides, the tools, the
 * prompts and the instructions, is held to what was approved, see
 * [PinSettings][com.davils.kapi.mcp.client.pin.PinSettings]. What a tool answers is data: an application that hands it
 * to a model has to expect that it tries to talk the model into something.
 *
 * Safe to use from several coroutines at once. The connection holds a session at the server or a line to it until it is
 * [closed][close], and runs a coroutine of its own only while somebody [listens][listen].
 *
 * @since 2.3.0
 */
public class Connection internal constructor(
    /**
     * How the connection works.
     *
     * @since 2.3.0
     */
    public val settings: ConnectionSettings,
    private val wiring: Wiring,
) {
    /**
     * Tells when the server says that something it offers changed. The next question for it asks the server. Only what
     * a server sends while the connection waits for an answer, over a line or while somebody [listens][listen] arrives
     * here.
     *
     * @since 2.3.0
     */
    public val changes: SharedFlow<DefinitionKind> = wiring.changes.asSharedFlow()

    /**
     * What the server says about the calls while they run, from [ConnectionSettings.logLevel] on; nothing without one.
     * It comes from the server: it is shown as plain text and believed like any other input. A collector gets what
     * arrives while it listens and loses the oldest of what it does not take in time.
     *
     * @since 2.3.0
     */
    public val logs: SharedFlow<LogEntry> = wiring.logs.asSharedFlow()

    /**
     * Opens the connection, if it is not open.
     *
     * @return how the server introduces itself, or why the connection is not open.
     * @since 2.3.0
     */
    public suspend fun open(): Outcome<ServerDetails, RemoteFailure> {
        val opened = wiring.host.opened()
        return opened.map(Opened::details).mapFailure(Setback::failure)
    }

    /**
     * Returns the tools of the server that are approved. They run at the server when a catalog calls them.
     *
     * @return the tools, or why there are none.
     * @since 2.3.0
     */
    public suspend fun tools(): Outcome<List<Tool>, RemoteFailure> = wiring.remote.tools
        .all()
        .map { found -> found.map(RemoteTool::tool) }

    /**
     * Returns the resources of the server. They are read at the server.
     *
     * @return the resources, or why there are none.
     * @since 2.3.0
     */
    public suspend fun resources(): Outcome<List<Resource>, RemoteFailure> = wiring.remote.resources.all()

    /**
     * Returns the templates of the server. Their resources are read at the server.
     *
     * @return the templates, or why there are none.
     * @since 2.3.0
     */
    public suspend fun templates(): Outcome<List<ResourceTemplate>, RemoteFailure> = wiring.remote.templates.all()

    /**
     * Returns the prompts of the server that are approved. They are rendered at the server.
     *
     * @return the prompts, or why there are none.
     * @since 2.3.0
     */
    public suspend fun prompts(): Outcome<List<Prompt>, RemoteFailure> = wiring.remote.prompts.all()

    /**
     * Calls a tool of the server directly. Nobody is asked for an approval and neither the arguments nor the result are
     * checked against the schemas of the tool; a catalog does both.
     *
     * @param name the name of the tool, as the server has it.
     * @param arguments its arguments.
     * @param context on whose behalf the tool is called and who takes its progress.
     * @return what the tool answers, or why it does not.
     * @since 2.3.0
     */
    public suspend fun call(
        name: String,
        arguments: JsonObject = NOTHING,
        context: CallContext = CallContext.EMPTY,
    ): Outcome<ToolReply, RemoteFailure> = wiring.remote.call(name = name, arguments = arguments, context = context)

    /**
     * Reads a resource of the server, or returns what was read before for as long as the server allows it.
     *
     * @param uri the URI of the resource.
     * @param context on whose behalf the resource is read.
     * @return the contents, or why there are none.
     * @since 2.3.0
     */
    public suspend fun read(
        uri: String,
        context: CallContext = CallContext.EMPTY,
    ): Outcome<ResourceReply, RemoteFailure> = wiring.remote.read(uri, context)

    /**
     * Renders a prompt of the server.
     *
     * @param name the name of the prompt, as the server has it.
     * @param arguments its arguments.
     * @param context on whose behalf the prompt is rendered.
     * @return the messages, or why there are none.
     * @since 2.3.0
     */
    public suspend fun render(
        name: String,
        arguments: Map<String, String> = emptyMap(),
        context: CallContext = CallContext.EMPTY,
    ): Outcome<PromptReply, RemoteFailure> = wiring.remote.render(name = name, arguments = arguments, context = context)

    /**
     * Asks the server for suggestions for an argument.
     *
     * @param query what is typed so far, and where.
     * @param context on whose behalf the server is asked.
     * @return the suggestions, or why there are none.
     * @since 2.3.0
     */
    public suspend fun complete(
        query: CompletionQuery,
        context: CallContext = CallContext.EMPTY,
    ): Outcome<Completion, RemoteFailure> = wiring.remote.complete(query, context)

    /**
     * Turns everything the server offers and somebody approved into a contribution, so that it stands in a catalog next
     * to the tools of the application. A call to it goes to the server. The contribution holds what the server offers
     * now; after a [change][changes] it takes a new one.
     *
     * The catalog believes the hints of the tools only if the server [is trusted][ConnectionSettings.isTrusted], so by
     * default every call needs an approval. A call counts as one more step deep, so servers that call each other end.
     *
     * @param namespace the namespace of the contribution.
     * @param configure adds to the contribution, such as an interceptor.
     * @return the contribution, or why there is none.
     * @throws ValidationException if the namespace or what [configure] adds is not valid.
     * @since 2.3.0
     */
    public suspend fun contribution(
        namespace: String,
        configure: ContributionBuilder.() -> Unit = {},
    ): Outcome<Contribution, RemoteFailure> = offered().map { found ->
        found.toContribution(namespace = namespace, isTrusted = settings.isTrusted, configure = configure)
    }

    /**
     * Listens to what the server says by itself, for as long as somebody collects the flow. Everybody who listens
     * shares one subscription, and a connection that breaks is made again.
     *
     * The flow begins with [ServerChange.Listening] and says it again after every interruption, because what was
     * asked before may be outdated then. It ends after [ServerChange.Ended], such as for a server that tells of
     * nothing, and never fails. Whoever collects slowly misses no change, but is told once about several of the same.
     *
     * @param kinds the lists whose changes it tells, every one by default.
     * @param resources the URIs of the resources whose changes it tells.
     * @return the changes.
     * @since 2.3.0
     */
    public fun listen(
        kinds: Set<DefinitionKind> = DefinitionKind.entries.toSet(),
        resources: Set<String> = emptySet(),
    ): Flow<ServerChange> = wiring.hub.changes(kinds.toSet(), resources.toSet()).transform { changes ->
        changes.forEach { change -> emit(change) }
    }

    /**
     * Offers what [contribution] does, and does it again whenever the server says that it changed, for as long as
     * somebody collects the flow. Hand every contribution to
     * [Catalog.replace][com.davils.kapi.mcp.core.catalog.Catalog.replace] and the catalog follows the server.
     *
     * A failure says that the server cannot be asked or heard at the moment; the contribution before it still counts,
     * and another one follows when the server is back. The flow ends when the connection does, when the server cannot
     * be asked for good, and after the first contribution of a server that does not tell of changes. It leaves the
     * catalog to its collector, so take the namespace out of it when it is no longer needed.
     *
     * @param namespace the namespace of the contributions.
     * @param configure adds to every contribution, such as an interceptor.
     * @return the contributions, or why there is none; it fails with a [ValidationException] if the namespace or what
     * [configure] adds is not valid.
     * @since 2.3.0
     */
    public fun contributions(
        namespace: String,
        configure: ContributionBuilder.() -> Unit = {},
    ): Flow<Outcome<Contribution, RemoteFailure>> {
        val mirror = Mirror(wiring.hub, settings.listening) { contribution(namespace, configure) }
        return mirror.contributions()
    }

    /**
     * Forgets every list, every resource that was kept and every definition somebody declined, so that the next
     * question asks the server and, if there is one, the reviewer again.
     *
     * @since 2.3.0
     */
    public suspend fun refresh() {
        wiring.guard.forgetRefusals()
        wiring.remote.expire()
    }

    /**
     * Logs out: withdraws the tokens at whoever issued them, as far as they allow it, and forgets them. The next
     * question that needs a login logs in again.
     *
     * @return whether somebody was logged in.
     * @since 2.3.0
     */
    public suspend fun logOut(): Boolean = wiring.login?.leave() == true

    /**
     * Closes the connection. Every open question fails, and so does every later one. Closing it twice does nothing.
     *
     * A connection the application is done with has to be closed: one that answers questions keeps a stream of an older
     * server open, and opens it again when it breaks, until then.
     *
     * @since 2.3.0
     */
    public suspend fun close() {
        try {
            wiring.host.close()
        } finally {
            wiring.hub.close()
        }
    }

    override fun toString(): String = "Connection($settings)"

    private suspend fun offered(): Outcome<Offered, RemoteFailure> {
        val start = open().map { details -> Offered(details.instructions) }
        val tools = start.flatMap { offered -> tools().map { found -> offered.copy(tools = found) } }
        val resources = tools.flatMap { offered -> resources().map { found -> offered.copy(resources = found) } }
        val templates = resources.flatMap { offered -> templates().map { found -> offered.copy(templates = found) } }
        return templates.flatMap { offered -> prompts().map { found -> offered.copy(prompts = found) } }
    }
}
