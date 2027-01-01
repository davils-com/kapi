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

package com.davils.kapi.mcp.client.question

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * What a server wants to know from a person. Immutable.
 *
 * The text comes from the server and may be meant to mislead: whoever shows it names the server, shows it as plain
 * text and lets the person decline. The address of an [InputRequest.Link] is shown in full and opened only when the
 * person says so, never before.
 *
 * @property server the name the application gave the server.
 * @property request what it asks.
 * @property subject the tool, the prompt or the resource that needs the answer, or `null` if an older server does not
 * say it.
 * @property caller who called it, or `null` if an older server does not say it.
 * @since 2.3.0
 */
public class ServerQuestion(
    public val server: String,
    public val request: InputRequest.Personal,
    public val subject: String? = null,
    public val caller: Caller? = null,
) {
    override fun toString(): String = "ServerQuestion(${SafeText.quoted(server)}, $request)"
}
