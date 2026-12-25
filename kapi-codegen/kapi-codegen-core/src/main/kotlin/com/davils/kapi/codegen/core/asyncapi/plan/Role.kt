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

package com.davils.kapi.codegen.core.asyncapi.plan

internal enum class Role(val label: String, val asker: Side, private val isRequest: Boolean) {
    ClientRequest("clientRequest", Side.Client, isRequest = true),
    ServerReply("serverReply", Side.Client, isRequest = false),
    ServerRequest("serverRequest", Side.Server, isRequest = true),
    ClientReply("clientReply", Side.Server, isRequest = false),
    ;

    val side: Side get() = asker.takeIf { isRequest } ?: asker.other

    fun keysOf(request: RequestPlan): List<String> = request.messages.takeIf { isRequest } ?: request.replies

    companion object {
        fun of(plan: ChannelPlan): List<Role> = entries.filter { role -> role.asker.requestsOf(plan).isNotEmpty() }
    }
}
