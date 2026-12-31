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

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.question.AnswerSettings
import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.client.question.QuestionKind
import com.davils.kapi.mcp.client.question.Root
import com.davils.kapi.mcp.client.question.RootSource
import com.davils.kapi.mcp.client.question.SamplingHandler
import com.davils.kapi.mcp.client.question.ServerQuestion
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.InputJson
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.mapFailure
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal class Answerer(private val settings: ConnectionSettings, private val events: Emitter<ConnectionEvent>) {
    private val answers: AnswerSettings = settings.answers

    private val places: Semaphore = Semaphore(answers.maxOpen)

    private val answering: Map<String, suspend (Demand) -> Outcome<JsonObject, ProtocolFailure>> = buildMap {
        if (answers.forms != null || answers.links != null) put(MethodNames.ELICIT, ::elicited)
        answers.sampling?.let { handler -> put(MethodNames.SAMPLE) { demand -> sampled(handler, demand) } }
        answers.roots?.let { source -> put(MethodNames.LIST_ROOTS) { _ -> rooted(source) } }
    }

    suspend fun answers(
        questions: Map<String, InputQuestion>,
        origin: Origin,
    ): Outcome<Map<String, JsonObject>, RemoteFailure> {
        val given = LinkedHashMap<String, JsonObject>()
        val failure = questions.entries.firstNotNullOfOrNull { [key, question] ->
            val answer = answer(key, question, origin)
            if (answer is Outcome.Success) given[key] = answer.value
            (answer as? Outcome.Failure)?.failure
        }
        return failure?.let { found -> Outcome.Failure(remoteFailureOf(found)) } ?: Outcome.Success(given)
    }

    suspend fun answer(key: String, question: InputQuestion, origin: Origin): Outcome<JsonObject, ProtocolFailure> {
        val answer = answering[question.method] ?: return Outcome.Failure(UNKNOWN)
        return placed { answer(Demand(key, question.params, origin)) }
    }

    private suspend fun placed(
        answer: suspend () -> Outcome<JsonObject, ProtocolFailure>,
    ): Outcome<JsonObject, ProtocolFailure> {
        if (!places.tryAcquire()) return Outcome.Failure(BUSY)
        try {
            return answer()
        } finally {
            places.release()
        }
    }

    private suspend fun elicited(demand: Demand): Outcome<JsonObject, ProtocolFailure> {
        val read = InputJson.read(demand.key, demand.params).mapFailure(::invalid)
        return read.flatMap { request ->
            val asked = when (request) {
                is InputRequest.Form -> answers.forms?.let { handler -> asked(handler, request, demand.origin) }
                is InputRequest.Link -> answers.links?.let { handler -> asked(handler, request, demand.origin) }
            }
            asked?.let { answer -> Outcome.Success(answer) } ?: Outcome.Failure(invalid(UNDECLARED))
        }
    }

    private suspend fun asked(handler: QuestionHandler, request: InputRequest, origin: Origin): JsonObject {
        val question = ServerQuestion(
            server = settings.name,
            request = request,
            subject = origin.subject,
            caller = origin.caller,
        )
        val kind = when (request) {
            is InputRequest.Form -> QuestionKind.Form
            is InputRequest.Link -> QuestionKind.Link
        }
        val answer = inTime(kind) { handler.answer(question) }
        return InputJson.answer(answer ?: InputAnswer.Cancelled, isLink = kind == QuestionKind.Link)
    }

    private suspend fun sampled(handler: SamplingHandler, demand: Demand): Outcome<JsonObject, ProtocolFailure> {
        val read = SamplingJson.read(settings.name, demand).mapFailure(::invalid)
        return read.flatMap { request ->
            val result = inTime(QuestionKind.Sampling) { handler.sample(request) }
            result?.let { found -> Outcome.Success(SamplingJson.write(found)) } ?: Outcome.Failure(REJECTED)
        }
    }

    private suspend fun rooted(source: RootSource): Outcome<JsonObject, ProtocolFailure> {
        val roots = inTime(QuestionKind.Roots) { source.roots() } ?: return Outcome.Failure(ProtocolFailure.INTERNAL)
        return Outcome.Success(JsonObject(mapOf("roots" to JsonArray(roots.map(::written)))))
    }

    private suspend fun <T : Any> inTime(kind: QuestionKind, ask: suspend () -> T?): T? {
        val answer = attempted { withTimeoutOrNull(answers.timeout) { ask() } }.getOrNull()
        events.emit { ConnectionEvent.Asked(server = settings.name, kind = kind, isAnswered = answer != null) }
        return answer
    }

    private fun remoteFailureOf(failure: ProtocolFailure): RemoteFailure =
        RemoteFailure.Unanswered.takeIf { failure.code in unanswered } ?: RemoteFailure.Unsupported

    private companion object {
        private const val UNDECLARED: String = "The client does not answer this kind of question"

        private val UNKNOWN: ProtocolFailure =
            ProtocolFailure(ErrorCodes.METHOD_NOT_FOUND, "The client does not offer this")

        private val BUSY: ProtocolFailure = ProtocolFailure(ErrorCodes.INTERNAL, "Too many questions are open")

        private val REJECTED: ProtocolFailure = ProtocolFailure(ErrorCodes.REJECTED, "The request was rejected")

        private val unanswered: Set<Int> = setOf(ErrorCodes.INTERNAL, ErrorCodes.REJECTED)

        private fun invalid(problem: String): ProtocolFailure = ProtocolFailure.invalidParams(problem)

        private fun written(root: Root): JsonObject = buildJsonObject {
            put("uri", JsonPrimitive(root.uri))
            root.name?.let { name -> put("name", JsonPrimitive(name)) }
        }
    }
}
