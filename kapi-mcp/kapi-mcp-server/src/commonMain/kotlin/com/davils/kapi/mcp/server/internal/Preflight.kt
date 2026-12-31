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

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.protocol.core.header.HeaderText
import com.davils.kapi.mcp.protocol.core.header.ParameterHeaders
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kapi.mcp.protocol.core.request.ToolParams
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.getOrElse
import com.davils.kore.core.outcome.getOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal class Preflight(
    private val catalog: Catalog,
    private val methods: Methods,
    private val versions: Versions,
) {
    fun refusalOf(request: Request, message: Message.Request, meta: RequestMeta): Refusal? =
        mismatch(HeaderNames.VERSION).takeUnless { isVersionNamed(request, meta) }
            ?: versions.problemOf(meta)?.let(::Refusal)
            ?: mismatch(HeaderNames.METHOD).takeIf { request.headers[HeaderNames.METHOD] != message.method }
            ?: Refusal(Methods.UNKNOWN, HttpStatus.NOT_FOUND).takeUnless { methods.isKnown(message.method) }
            ?: mismatch(HeaderNames.NAME).takeUnless { isNamed(request, message) }
            ?: parameterProblem(request, message)

    private fun isVersionNamed(request: Request, meta: RequestMeta): Boolean =
        meta.version == null || request.headers[HeaderNames.VERSION] == meta.version

    private fun isNamed(request: Request, message: Message.Request): Boolean {
        val member = subjects[message.method] ?: return true
        val name = (message.params[member] as? JsonPrimitive)?.contentOrNull
        return request.headers[HeaderNames.NAME]?.let(HeaderText::decodeOrNull) == name
    }

    private fun parameterProblem(request: Request, message: Message.Request): Refusal? {
        val called = message.takeIf { asked -> asked.method == MethodNames.CALL_TOOL } ?: return null
        val params = ParamsReader.tool(called.params).getOrNull()
        return params?.let { found -> parameterProblem(request, found) }
    }

    private fun parameterProblem(request: Request, params: ToolParams): Refusal? {
        val tool = catalog.toolFor(params.name, Caller(request.principal)) ?: return null
        val headers = ParameterHeaders.of(tool.definition.input).getOrElse { emptyList() }
        val broken = headers.firstOrNull { header -> !header.matches(request.headers[header.name], params.arguments) }
        return broken?.let { header -> mismatch(header.name) }
    }

    private fun mismatch(header: String): Refusal =
        Refusal(ProtocolFailure(ErrorCodes.HEADER_MISMATCH, "$header does not say what the message says"))

    private companion object {
        const val TASK_ID: String = "taskId"

        val subjects: Map<String, String> = mapOf(
            MethodNames.CALL_TOOL to "name",
            MethodNames.GET_PROMPT to "name",
            MethodNames.READ_RESOURCE to "uri",
            MethodNames.GET_TASK to TASK_ID,
            MethodNames.UPDATE_TASK to TASK_ID,
            MethodNames.CANCEL_TASK to TASK_ID,
        )
    }
}
