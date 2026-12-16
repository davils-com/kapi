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

package com.davils.kapi.runtime.core.log

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder

/**
 * Writes the records of one client or server of kapi to a child of the logger of its settings, and contains every
 * failure of the logger, so logging never changes what a call or a request does.
 *
 * It is the only way the runtime of kapi calls a logger. A record is built only when its level is enabled, so a
 * disabled level costs one level check and allocates nothing. A logger that throws, a cancellation included, or that
 * cannot make its child, writes nothing; a `VirtualMachineError` passes through, as with Kore's `isolated`
 * everywhere. Messages are constant sentences; what a call, a request or a peer brings appears only as a field value,
 * and never a body, a token or the value of a header such as `Authorization`, `Cookie` or a signature.
 *
 * A writer is safe to use from several threads.
 *
 * @param logger the logger of the settings; [Logger.None] writes nothing.
 * @param child the name of the child of [logger] the records go to, such as `client` or `server`.
 * @since 2.0.0
 */
@DavilsInternal
public class LogWriter(logger: Logger, child: String) {
    /**
     * Whether the settings name a logger at all; `false` for [Logger.None], so a caller skips the work of a record that
     * would go nowhere.
     *
     * @since 2.0.0
     */
    public val isActive: Boolean = logger !== Logger.None

    @PublishedApi
    internal val target: Logger = isolated { logger.child(child) }.getOrDefault(Logger.None)

    /**
     * Writes the record [event] builds at [level] if the level is enabled.
     *
     * @param level the level of the record.
     * @param event adds the fields of the record and returns its message, a constant sentence.
     * @since 2.0.0
     */
    public inline fun write(level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        if (!isActive) return
        val _ = isolated { target.log(level, event) }
    }

    /**
     * Writes the record [event] builds at [level] if [occurrences] reports this occurrence, the first, the second, the
     * fourth and every further power of two, with the count so far as the field `kapi.occurrences`.
     *
     * @param occurrences the count of the record.
     * @param level the level of the record.
     * @param event adds the fields of the record and returns its message, a constant sentence.
     * @since 2.0.0
     */
    public inline fun repeated(
        occurrences: Occurrences,
        level: LogLevel,
        crossinline event: LogEventBuilder.() -> String,
    ) {
        if (!isActive) return
        val count = occurrences.next()
        if (count == 0L) return
        write(level) {
            field(name = OCCURRENCES, value = count)
            event()
        }
    }

    /**
     * The names of the fields every record of kapi may carry.
     *
     * @since 2.0.0
     */
    public companion object {
        /**
         * The number of occurrences of a repeated record so far.
         *
         * @since 2.0.0
         */
        public const val OCCURRENCES: String = "kapi.occurrences"
    }
}
