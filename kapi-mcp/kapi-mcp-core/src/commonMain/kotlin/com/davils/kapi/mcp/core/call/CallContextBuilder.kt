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

package com.davils.kapi.mcp.core.call

import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Declares a [CallContext]. Not thread-safe; the context it builds is.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class CallContextBuilder internal constructor() : ValidatingBuilder<CallContext>() {
    override val subject: String get() = "call context"

    internal var sink: ProgressSink? = null

    internal var log: LogSink? = null

    internal var logLevel: LogLevel? = null

    /**
     * See [CallContext.caller].
     *
     * @since 2.3.0
     */
    public var caller: Caller = Caller.ANONYMOUS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CallContext.metadata].
     *
     * @since 2.3.0
     */
    public var metadata: JsonObject = JsonSize.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CallContext.answers].
     *
     * @since 2.3.0
     */
    public var answers: Map<String, InputAnswer> = emptyMap()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CallContext.state].
     *
     * @since 2.3.0
     */
    public var state: JsonElement? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CallContext.askable].
     *
     * @since 2.3.0
     */
    public var askable: Set<InputKind> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CallContext.depth].
     *
     * @since 2.3.0
     */
    public var depth: Int = 0
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Sets where the progress of the call goes.
     *
     * @param sink takes the reports.
     * @since 2.3.0
     */
    public fun onProgress(sink: ProgressSink) {
        checkOpen()
        this.sink = sink
    }

    /**
     * Sets where what the call says about itself goes.
     *
     * @param level the lowest level that is wanted.
     * @param sink takes the entries.
     * @since 2.3.0
     */
    public fun onLog(level: LogLevel, sink: LogSink) {
        checkOpen()
        logLevel = level
        log = sink
    }

    override fun assemble(): CallContext = CallContext(this)
}
