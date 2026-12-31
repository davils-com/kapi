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

package com.davils.kapi.mcp.server.fixture

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first

internal class Board(name: String = "b") {
    private val changes: MutableSharedFlow<Unit> = MutableSharedFlow()

    val told: CompletableDeferred<Unit> = CompletableDeferred()

    val uri: String = "note://$name"

    val contribution: Contribution = contribution(name) {
        resource(uri = uri, name = "board") {
            updates = changes
            read { request -> ResourceResult(listOf(ResourceContents.Text(uri = request.uri, text = "Hi"))) }
        }
        tool("touch") {
            hints { isReadOnly = true }
            handle {
                change()
                told.await()
                ToolResult.text("touched")
            }
        }
    }

    suspend fun change() {
        val _ = changes.subscriptionCount.first { count -> count > 0 }
        changes.emit(Unit)
    }

    suspend fun isLeft() {
        val _ = changes.subscriptionCount.first { count -> count == 0 }
    }
}
