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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.ResourceResult
import kotlinx.coroutines.flow.MutableSharedFlow

private const val TEXT: String = "test://static-text"

private const val BINARY: String = "test://static-binary"

private const val WATCHED: String = "test://watched-resource"

private const val DATA: String = "test://template/{id}/data"

private const val JSON: String = "application/json"

internal fun ContributionBuilder.readings() {
    resource(uri = TEXT, name = "static-text") {
        description = "A text"
        mediaType = "text/plain"
        read { ResourceResult(listOf(textOf(uri = TEXT, text = "This is the content of the static text resource."))) }
    }
    resource(uri = BINARY, name = "static-binary") {
        description = "An image"
        mediaType = PNG
        read { ResourceResult(listOf(ResourceContents.Binary(uri = BINARY, bytes = pixel, mediaType = PNG))) }
    }
    resource(uri = WATCHED, name = "watched-resource") {
        description = "A text that may change"
        updates = MutableSharedFlow()
        read { ResourceResult(listOf(textOf(uri = WATCHED, text = "Nothing new"))) }
    }
    template(uriTemplate = DATA, name = "data") {
        description = "The data of an id"
        mediaType = JSON
        read { request ->
            val id = request.variables.getValue("id")
            val text = """{"id":"$id","templateTest":true,"data":"Data for ID: $id"}"""
            ResourceResult(listOf(ResourceContents.Text(uri = request.uri, text = text, mediaType = JSON)))
        }
    }
}

private fun textOf(uri: String, text: String): ResourceContents =
    ResourceContents.Text(uri = uri, text = text, mediaType = "text/plain")
