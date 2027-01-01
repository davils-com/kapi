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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.ProgressSink
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.header.ParameterHeader
import com.davils.kapi.mcp.protocol.core.json.Freshness
import com.davils.kapi.mcp.protocol.core.json.ReplyReader
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

@OptIn(DavilsInternal::class)
internal class Remote(
    private val settings: ConnectionSettings,
    parts: HostParts,
    host: Host,
    updatesOf: ((String) -> Flow<Unit>)?,
    areHeadersSent: Boolean,
) {
    private val asker: Asker = Asker(settings, host, parts.gate)

    private val lister: Lister = Lister(
        settings = settings,
        host = host,
        asker = asker,
        guard = parts.guard,
        events = parts.events,
    )

    private val passage: Passage = Passage(settings)

    private val dialogue: Dialogue = Dialogue(
        settings = settings,
        answerer = parts.answerer,
        follower = Follower(settings = settings, asker = asker, answerer = parts.answerer, passage = passage),
        passage = passage,
    )

    private val sources: Sources = Sources(
        handlers = Handlers(server = settings.name, remote = this, passage = passage, updates = updatesOf),
        areHeadersSent = areHeadersSent,
    )

    private val kept: KeptResources = KeptResources(settings.limits, settings.timeSource)

    val tools: Shelf<RemoteTool> = Shelf(sources.tools, lister)

    val resources: Shelf<Resource> = Shelf(sources.resources, lister)

    val templates: Shelf<ResourceTemplate> = Shelf(sources.templates, lister)

    val prompts: Shelf<Prompt> = Shelf(sources.prompts, lister)

    fun parametersOf(tool: String): List<ParameterHeader> = tools.knownOrNull(tool)?.headers.orEmpty()

    fun expire() {
        listOf(tools, prompts).forEach(Shelf<*>::expire)
        expireResources()
    }

    fun expireResources() {
        listOf(resources, templates).forEach(Shelf<*>::expire)
        kept.clear()
    }

    fun expireResource(uri: String) {
        kept.forget(uri)
    }

    suspend fun call(name: String, arguments: JsonObject, context: CallContext): Outcome<ToolReply, RemoteFailure> =
        tools.find(name).flatMap { found -> called(found, Params.call(name, arguments, context), context) }

    suspend fun read(uri: String, context: CallContext): Outcome<ResourceReply, RemoteFailure> {
        val held = kept.find(uri)?.let { reply -> Outcome.Success(reply) }
        return held ?: fetched(uri, context)
    }

    suspend fun render(
        name: String,
        arguments: Map<String, String>,
        context: CallContext,
    ): Outcome<PromptReply, RemoteFailure> = prompts.find(name).flatMap { _ ->
        val question = Question(
            method = MethodNames.GET_PROMPT,
            params = Params.render(name, arguments, context),
            timeout = settings.timeout,
            sink = sinkOf(context),
        )
        val answer = dialogue.ask(context, Step(question, Origin(name, context.caller), send = asker::ask))
        answer.flatMap { found -> Replies.read(found, ReplyReader::prompt) { asked -> asked } }
    }

    suspend fun complete(query: CompletionQuery, context: CallContext): Outcome<Completion, RemoteFailure> {
        val question = Question(
            method = MethodNames.COMPLETE,
            params = Params.complete(query, context),
            timeout = settings.timeout,
        )
        return asker.ask(question).flatMap { json -> Replies.read(json, ReplyReader::completion) }
    }

    private suspend fun called(
        found: RemoteTool,
        params: JsonObject,
        context: CallContext,
    ): Outcome<ToolReply, RemoteFailure> {
        val hints = found.tool.definition.hints
        val question = Question(
            method = MethodNames.CALL_TOOL,
            params = params,
            timeout = settings.callTimeout,
            sink = sinkOf(context),
            isRepeatable = settings.isTrusted && (hints.isReadOnly || hints.isIdempotent),
        )
        val name = found.tool.definition.name
        val step = Step(question, Origin(name, context.caller)) { asked -> sent(name, asked) }
        val answer = dialogue.ask(context, step)
        return answer.flatMap { read -> Replies.read(read, ReplyReader::tool) { asked -> asked } }
    }

    private suspend fun sent(name: String, question: Question): Outcome<JsonObject, RemoteFailure> {
        val first = asker.ask(question)
        return first.takeUnless(::isOutdated) ?: calledAgain(name, question)
    }

    private suspend fun calledAgain(name: String, question: Question): Outcome<JsonObject, RemoteFailure> {
        tools.expire()
        return tools.find(name).flatMap { _ -> asker.ask(question) }
    }

    private fun isOutdated(outcome: Outcome<JsonObject, RemoteFailure>): Boolean =
        codeOf(outcome) == ErrorCodes.HEADER_MISMATCH

    private suspend fun fetched(uri: String, context: CallContext): Outcome<ResourceReply, RemoteFailure> {
        val question = Question(
            method = MethodNames.READ_RESOURCE,
            params = Params.read(uri, context),
            timeout = settings.timeout,
            sink = sinkOf(context),
        )
        val answer = dialogue.ask(context, Step(question, Origin(uri, context.caller), send = asker::ask))
        val isMissing = codeOf(answer) in missing
        val read = answer.flatMap { found ->
            val reply = Replies.read(found, ReplyReader::resource) { asked -> asked }
            reply.map { fresh -> kept(uri, found, fresh) }
        }
        return read.takeUnless { isMissing } ?: Outcome.Success(ResourceMissing)
    }

    private fun kept(uri: String, answer: Answer, reply: ResourceReply): ResourceReply {
        val json = (answer as? Answer.Done)?.takeIf(Answer.Done::isFirst)?.json ?: return reply
        kept.keep(
            uri = uri,
            reply = reply,
            length = JsonLengths.of(json),
            timeToLive = Freshness.of(json).timeToLive,
        )
        return reply
    }

    private fun codeOf(outcome: Outcome<*, RemoteFailure>): Int? {
        val refusal = outcome.failureOrNull() as? RemoteFailure.Refused
        return refusal?.code
    }

    private fun sinkOf(context: CallContext): ProgressSink? = ProgressSink { done, total, message ->
        context.progress(done = done, total = total, message = message)
    }.takeIf { context.isProgressWanted }

    private companion object {
        private const val RESOURCE_MISSING: Int = -32_002

        private val missing: Set<Int> = setOf(RESOURCE_MISSING, ErrorCodes.INVALID_PARAMS)
    }
}
