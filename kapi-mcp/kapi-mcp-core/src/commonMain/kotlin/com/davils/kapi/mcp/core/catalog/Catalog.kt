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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.internal.CatalogState
import com.davils.kapi.mcp.core.internal.CatalogTelemetry
import com.davils.kapi.mcp.core.internal.Execution
import com.davils.kapi.mcp.core.internal.Lookups
import com.davils.kapi.mcp.core.internal.Registry
import com.davils.kapi.mcp.core.internal.ToolCalls
import com.davils.kapi.mcp.core.internal.updatesOf
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.tool.ToolDefinition
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.json.JsonObject

/**
 * Holds what the parts of an application contribute and serves calls of it. Made with [catalog].
 *
 * Contributions come and go while the catalog is used, each as a whole. Every call passes the same steps, whichever
 * server or program makes it: the caller must see the entry, the arguments must match their schema, the interceptors
 * agree, the approval is given for exactly these arguments and the audit is written. Then the handler runs within the
 * limits, contained and as the principal of the caller. Nothing it throws leaves the catalog.
 *
 * A catalog runs in the coroutine of its callers, starts nothing on its own and holds nothing that must be released, so
 * one that is no longer used needs no [close]. Thread-safe.
 *
 * @property settings the settings of the catalog.
 * @since 2.3.0
 */
public class Catalog internal constructor(schemas: SchemaCompiler, public val settings: CatalogSettings) {
    private val telemetry: CatalogTelemetry = CatalogTelemetry(settings)

    private val registry: Registry = Registry(schemas, settings, telemetry)

    private val execution: Execution = Execution(settings.limits)

    private val toolCalls: ToolCalls = ToolCalls(settings, execution, telemetry)

    private val lookups: Lookups = Lookups(execution, telemetry)

    /**
     * Everything the catalog offers at the moment, whoever asks.
     *
     * @since 2.3.0
     */
    public val snapshot: CatalogSnapshot get() = registry.state.snapshot

    /**
     * Everything the catalog offers, now and after every change. A collector that is slower than the changes gets the
     * latest one.
     *
     * @since 2.3.0
     */
    public val snapshots: Flow<CatalogSnapshot> = registry.snapshots.distinctUntilChanged()

    /**
     * Returns what [caller] sees of the catalog at the moment, without the servers the contributions ask for.
     *
     * @param caller who asks.
     * @return what the caller sees.
     * @since 2.3.0
     */
    public fun snapshotFor(caller: Caller): CatalogSnapshot = snapshot.filtered { offer -> isVisible(offer, caller) }

    /**
     * Returns a tool as [caller] sees it at the moment, without going through the others.
     *
     * @param name the name of the tool in the catalog, which may come from an attacker.
     * @param caller who asks.
     * @return the tool, or `null` if there is none or the caller does not see it.
     * @since 2.3.0
     */
    public fun toolFor(name: String, caller: Caller): Offer<ToolDefinition>? {
        val offer = registry.state.tool(name)?.offer
        return offer?.takeIf { found -> isVisible(found, caller) }
    }

    /**
     * Adds [contribution] as a whole or not at all.
     *
     * @param contribution the contribution.
     * @return nothing, or why the catalog did not take it.
     * @since 2.3.0
     */
    public fun add(contribution: Contribution): Outcome<Unit, CatalogRefusal> =
        registry.add(contribution, isReplacing = false)

    /**
     * Adds [contribution] in one step in place of the one with the same namespace, or as a new one if there is none.
     * Calls of the earlier one that run already go on to their end; if the catalog refuses the new one, the earlier one
     * stays.
     *
     * @param contribution the contribution.
     * @return nothing, or why the catalog did not take it.
     * @since 2.3.0
     */
    public fun replace(contribution: Contribution): Outcome<Unit, CatalogRefusal> =
        registry.add(contribution, isReplacing = true)

    /**
     * Refuses new calls of the contributions with [namespaces] and waits until none of theirs runs any more, so that
     * they can leave without cutting a call off. The contributions stay in the lists until [remove]; [resume] takes
     * them back. It waits as long as the calls take, so a caller that must not wait puts it in a timeout, after which
     * the contributions still refuse new calls.
     *
     * @param namespaces the namespaces; those the catalog does not have are ignored.
     * @since 2.3.0
     */
    public suspend fun drain(namespaces: Set<String>) {
        registry.drain(namespaces)
    }

    /**
     * Lets the contributions with [namespaces] serve calls again after [drain].
     *
     * @param namespaces the namespaces; those the catalog does not have are ignored.
     * @since 2.3.0
     */
    public fun resume(namespaces: Set<String>) {
        registry.resume(namespaces)
    }

    /**
     * Removes the contributions with [namespaces] at once. Calls of theirs that still run are cancelled and end as
     * [com.davils.kapi.mcp.core.call.Unavailability.Withdrawn]. The catalog keeps no reference to them afterwards.
     *
     * @param namespaces the namespaces; those the catalog does not have are ignored.
     * @since 2.3.0
     */
    public fun remove(namespaces: Set<String>) {
        registry.remove(namespaces)
    }

    /**
     * Calls a tool.
     *
     * @param name the name of the tool in the catalog, which may come from an attacker.
     * @param arguments the arguments, which may come from an attacker.
     * @param context who calls and what came with the call.
     * @return how the call ended.
     * @since 2.3.0
     */
    public suspend fun call(
        name: String,
        arguments: JsonObject,
        context: CallContext = CallContext.EMPTY,
    ): CallOutcome<ToolReply> {
        val state = registry.state
        val tool = state.tool(name)?.takeIf { found -> isVisible(found.offer, context.caller) }
        if (tool == null) return CallOutcome.Unknown
        val chain = state.interceptorsOf(tool, settings.interceptorReach)
        return toolCalls.call(tool = tool, contributed = chain, arguments = arguments, context = context)
    }

    /**
     * Reads a resource, one with this URI or else the first template that matches it.
     *
     * @param uri the URI, which may come from an attacker.
     * @param context who reads and what came with the request.
     * @return how the request ended.
     * @since 2.3.0
     */
    public suspend fun read(uri: String, context: CallContext = CallContext.EMPTY): CallOutcome<ResourceReply> {
        val target = registry.state.resource(uri) { offer -> isVisible(offer, context.caller) }
            ?: return CallOutcome.Unknown
        return lookups.read(target, uri, context)
    }

    /**
     * Renders a prompt.
     *
     * @param name the name of the prompt in the catalog, which may come from an attacker.
     * @param arguments the arguments, which may come from an attacker.
     * @param context who asks and what came with the request.
     * @return how the request ended.
     * @since 2.3.0
     */
    public suspend fun render(
        name: String,
        arguments: Map<String, String> = emptyMap(),
        context: CallContext = CallContext.EMPTY,
    ): CallOutcome<PromptReply> {
        val prompt = registry.state.prompt(name)?.takeIf { found -> isVisible(found.offer, context.caller) }
            ?: return CallOutcome.Unknown
        return lookups.render(prompt, arguments, context)
    }

    /**
     * Suggests values for an argument of a prompt or a variable of a template.
     *
     * @param query what is being filled in, which may come from an attacker.
     * @param context who asks and what came with the request.
     * @return the suggestions, none for something that suggests nothing, or how the request ended otherwise.
     * @since 2.3.0
     */
    public suspend fun complete(
        query: CompletionQuery,
        context: CallContext = CallContext.EMPTY,
    ): CallOutcome<Completion> {
        val target = registry.state.completable(query.target)
        val visible = target?.takeIf { found -> isVisible(found.offer, context.caller) } ?: return CallOutcome.Unknown
        return lookups.complete(visible, query, context)
    }

    /**
     * Returns what tells when the contents of a resource change, for a server whose client is subscribed to it. The
     * flow stays with the URI: it tells once when the resource was replaced or came back, and goes on with the changes
     * of the new one. It is silent while there is no such resource and after its contribution failed to tell, and it
     * ends with the catalog.
     *
     * @param uri the URI of the resource, which may come from an attacker.
     * @param caller who is subscribed.
     * @return the changes, or `null` if the caller sees no such resource or it does not tell.
     * @since 2.3.0
     */
    public fun updatesOf(uri: String, caller: Caller): Flow<Unit>? {
        val find = { state: CatalogState -> state.fixed(uri)?.takeIf { found -> isVisible(found.offer, caller) } }
        val resource = find(registry.state) ?: return null
        return resource.item.updates?.let { registry.states.updatesOf(find) }
    }

    /**
     * Removes every contribution, cancels their calls and takes no further one. Does nothing for a closed catalog.
     *
     * @since 2.3.0
     */
    public fun close() {
        registry.close()
    }

    /**
     * Shows how much the catalog offers.
     *
     * @return the catalog as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Catalog($snapshot)"

    private fun isVisible(offer: Offer<*>, caller: Caller): Boolean =
        isolated { settings.visibility.isVisible(offer, caller) }.getOrDefault(false)
}
