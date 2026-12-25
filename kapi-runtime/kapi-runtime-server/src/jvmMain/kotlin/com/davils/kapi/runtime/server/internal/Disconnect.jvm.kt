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

package com.davils.kapi.runtime.server.internal

import com.davils.kore.core.failure.isolated
import io.ktor.server.application.ApplicationCall

private const val CONTEXT_GETTER: String = "getContext"

private const val CONTEXT_TYPE: String = "io.netty.channel.ChannelHandlerContext"

private const val CLOSE: String = "close"

internal actual fun disconnect(call: ApplicationCall): Boolean {
    val engine = call.engineCall
    val getter = engine.javaClass.methods.firstOrNull { method ->
        method.name == CONTEXT_GETTER && method.returnType.name == CONTEXT_TYPE
    }
    val closed = getter?.let { found ->
        isolated { found.returnType.getMethod(CLOSE).invoke(found.invoke(engine)) }
    }
    return closed?.isSuccess == true
}
