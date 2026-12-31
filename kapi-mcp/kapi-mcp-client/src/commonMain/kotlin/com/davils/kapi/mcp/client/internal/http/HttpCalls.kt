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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.event.StoreKind
import com.davils.kapi.mcp.client.internal.FailureTypes
import com.davils.kapi.mcp.client.internal.Replies
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.protocol.core.header.HeaderText
import com.davils.kapi.mcp.protocol.core.header.ParameterHeader
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.security.Secret
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrNull
import com.davils.kore.core.outcome.map
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val TASK: String = "taskId"

private const val POST: String = "POST"

private const val GET: String = "GET"

private const val NAME: String = "name"

@OptIn(DavilsInternal::class)
internal class HttpCalls(
    private val settings: ConnectionSettings,
    private val endpoint: RemoteEndpoint.Http,
    private val events: Emitter<ConnectionEvent>,
    private val parametersOf: (String) -> List<ParameterHeader>,
) {
    private val named: Map<String, String> = mapOf(
        MethodNames.CALL_TOOL to NAME,
        MethodNames.GET_PROMPT to NAME,
        MethodNames.READ_RESOURCE to "uri",
        MethodNames.GET_TASK to TASK,
        MethodNames.UPDATE_TASK to TASK,
        MethodNames.CANCEL_TASK to TASK,
    )

    private val alternatives: List<List<SecurityUse>> =
        listOf(emptyList(), listOf(SecurityUse(LOGIN, CredentialPlacement.Bearer)))

    private val security: List<List<SecurityUse>> = alternatives.takeIf { settings.login != null }.orEmpty()

    suspend fun question(request: Message.Request, session: HttpSession?): Outcome<Call, Setback> {
        val version = RequestMeta.of(request.params).map(RequestMeta::version)
        val fields = version.getOrNull()?.let { found -> statelessFields(request, found) } ?: sessionFields(session)
        return call(Sending(operation = request.method, method = POST, fields = fields, message = request))
    }

    suspend fun report(message: Message, session: HttpSession): Outcome<Call, Setback> {
        val operation = (message as? Message.Notification)?.method ?: "answer"
        return call(Sending(operation = operation, method = POST, fields = sessionFields(session), message = message))
    }

    suspend fun resumption(request: Message.Request, session: HttpSession, last: String): Outcome<Call, Setback> {
        val fields = sessionFields(session) + (HeaderNames.LAST_EVENT to last)
        return call(Sending(operation = request.method, method = GET, fields = fields, message = null))
    }

    suspend fun listening(session: HttpSession?): Outcome<Call, Setback> =
        call(Sending(operation = "listen", method = GET, fields = sessionFields(session), message = null))

    suspend fun farewell(session: HttpSession): Outcome<Call, Setback> =
        call(Sending(operation = "close", method = "DELETE", fields = sessionFields(session), message = null))

    private suspend fun call(sending: Sending): Outcome<Call, Setback> = secrets().map { secrets ->
        apiCall(operation = sending.operation, method = sending.method) {
            destination(endpoint.url)
            accept(MediaRange.Json)
            accept(eventStream)
            val fields = endpoint.headers + secrets.mapValues { [_, secret] -> secret.reveal() } + sending.fields
            fields.forEach { [name, value] -> header(name = name, value = value) }
            sending.message?.let { message -> body(MediaType.Json, encoded(message)) }
            security.forEach(::security)
            timeout(connect = settings.openTimeout)
            isIdempotent = false
        }
    }

    private fun encoded(message: Message): ByteString {
        val text = message.toJson().toString()
        return text.encodeToByteString()
    }

    private suspend fun secrets(): Outcome<Map<String, Secret>, Setback> {
        val found = LinkedHashMap<String, Secret>()
        endpoint.secretHeaders.forEach { [field, name] -> secretOrNull(name)?.let { secret -> found[field] = secret } }
        val missing = endpoint.secretHeaders.entries.firstOrNull { [field, _] -> field !in found }
            ?: return Outcome.Success(found)
        return Outcome.Failure(Setback(RemoteFailure.SecretMissing(missing.value)))
    }

    private suspend fun secretOrNull(name: String): Secret? {
        val found = attempted { settings.secrets?.secret(name) }
        found.exceptionOrNull()?.let { failure ->
            events.emit { ConnectionEvent.StoreFailed(settings.name, StoreKind.Secrets, FailureTypes.of(failure)) }
        }
        return found.getOrNull()
    }

    private fun sessionFields(session: HttpSession?): Map<String, String> {
        val held = session ?: return emptyMap()
        return fieldsOf(HeaderNames.VERSION to held.version, HeaderNames.SESSION to held.id)
    }

    private fun statelessFields(request: Message.Request, version: String): Map<String, String> {
        val name = named[request.method]?.let { member -> Replies.textIn(request.params, member) }
        val fields = fieldsOf(
            HeaderNames.VERSION to version,
            HeaderNames.METHOD to request.method,
            HeaderNames.NAME to name?.let(HeaderText::encode),
        )
        val tool = name.takeIf { request.method == MethodNames.CALL_TOOL } ?: return fields
        return fields + parameterFields(request.params, tool)
    }

    private fun fieldsOf(vararg fields: Pair<String, String?>): Map<String, String> {
        val present = fields.mapNotNull { [name, value] -> value?.let { text -> name to text } }
        return present.toMap()
    }

    private fun parameterFields(params: JsonObject, tool: String): Map<String, String> {
        val arguments = params.getValue("arguments").jsonObject
        val fields = parametersOf(tool).mapNotNull { parameter ->
            parameter.valueIn(arguments)?.let { value -> parameter.name to HeaderText.encode(value) }
        }
        return fields.toMap()
    }

    private data class Sending(
        val operation: String,
        val method: String,
        val fields: Map<String, String>,
        val message: Message?,
    )

    companion object {
        const val LOGIN: String = "login"

        private val eventStream: MediaRange = MediaRange.of("text/event-stream")
    }
}
