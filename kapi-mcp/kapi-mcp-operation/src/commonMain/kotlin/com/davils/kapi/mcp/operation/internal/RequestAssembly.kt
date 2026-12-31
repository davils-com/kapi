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

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.mcp.operation.ArgumentPlace
import com.davils.kapi.mcp.operation.OperationTool
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallBuilder
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kore.core.outcome.Outcome
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

internal class RequestAssembly(private val tool: OperationTool) {
    private val pieces: List<PathPiece> = PathPiece.of(tool.path)
    private val byWireName: Map<String, ArgumentBinding> = tool.arguments
        .filter { argument -> argument.place == ArgumentPlace.Path }
        .associateBy { argument -> argument.format.name }

    fun assemble(arguments: Map<String, JsonElement>): Outcome<Call, CallFailure> {
        val given = arguments + tool.fixed
        val present = given.filterValues { value -> value !is JsonNull }
        val refused = mutableListOf<String>()
        val call = tool.request.change {
            pieces.forEach { piece -> place(piece, present, refused) }
            tool.arguments.forEach { argument -> place(argument, present, refused) }
            place(given, refused)
        }
        val failure = refused.firstOrNull()?.let(CallFailure::ParameterRefused) ?: call.refusal
        return failure?.let { found -> Outcome.Failure(found) } ?: Outcome.Success(call)
    }

    private fun CallBuilder.place(piece: PathPiece, present: Map<String, JsonElement>, refused: MutableList<String>) {
        when (piece) {
            is PathPiece.Literal -> path(piece.text)
            is PathPiece.Variable -> segment(piece.name, present, refused)
        }
    }

    private fun CallBuilder.segment(name: String, present: Map<String, JsonElement>, refused: MutableList<String>) {
        val argument = byWireName.getValue(name)
        val value = present[argument.name]?.let(ArgumentValues::valueOf)
        if (value == null) refused += argument.name
        if (value != null) path(argument.format, value)
    }

    private fun CallBuilder.place(
        argument: ArgumentBinding,
        present: Map<String, JsonElement>,
        refused: MutableList<String>,
    ) {
        val element = present[argument.name] ?: return
        val value = ArgumentValues.valueOf(element)
        val isRefused = value == null && argument.place != ArgumentPlace.QueryText
        if (isRefused) refused += argument.name
        val text = value ?: ParameterValue.Text("")
        when (argument.place) {
            ArgumentPlace.Path -> Unit
            ArgumentPlace.Query -> query(argument.format, text)
            ArgumentPlace.QueryText -> queryString(element.toString())
            ArgumentPlace.Header -> header(argument.format, text)
            ArgumentPlace.Cookie -> cookie(argument.format, text)
        }
    }

    private fun CallBuilder.place(given: Map<String, JsonElement>, refused: MutableList<String>) {
        val body = tool.body ?: return
        val value = given[body.name] ?: return
        place(body, value, refused)
    }

    private fun CallBuilder.place(body: BodyBinding, value: JsonElement, refused: MutableList<String>) {
        when (body) {
            is BodyBinding.Json -> body(body.mediaType, value.toString().encodeToByteString())
            is BodyBinding.Form -> form(body, value, refused)
        }
    }

    private fun CallBuilder.form(body: BodyBinding.Form, value: JsonElement, refused: MutableList<String>) {
        val members = value as? JsonObject
        val present = members.orEmpty().filterValues { member -> member !is JsonNull }
        if (members == null) refused += body.name
        form {
            present.forEach { [name, member] -> fields(name, textsOf(member, isJson = name in body.jsonFields)) }
        }
    }

    private fun textsOf(value: JsonElement, isJson: Boolean): List<String> {
        val text = ArgumentValues.textOf(value)
        val texts = (value as? JsonArray)?.let(ArgumentValues::textsOf)
        val plain = texts ?: listOfNotNull(text)
        return plain.takeUnless { isJson || (text == null && texts == null) } ?: listOf(value.toString())
    }
}
