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

package com.davils.kapi.mcp.core.telemetry

import com.davils.konfetti.core.Event
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.time.Duration

/**
 * An event of a catalog on the topic [CatalogTopics.EVENTS].
 *
 * An event names contributions and what they declare and never carries an argument, an answer, a caller or the message
 * of a failure. Events are immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface CatalogEvent : Event {
    /**
     * A contribution was added or took the place of an earlier one of its namespace.
     *
     * @property namespace the namespace of the contribution.
     * @property isReplacement whether it took the place of an earlier one.
     * @since 2.3.0
     */
    public class Added internal constructor(public val namespace: String, public val isReplacement: Boolean) :
        CatalogEvent {
        override fun toString(): String = "Added($namespace, isReplacement=$isReplacement)"
    }

    /**
     * A contribution left.
     *
     * @property namespace the namespace of the contribution.
     * @since 2.3.0
     */
    public class Removed internal constructor(public val namespace: String) : CatalogEvent {
        override fun toString(): String = "Removed($namespace)"
    }

    /**
     * A tool, a resource, a prompt or a completion was called.
     *
     * @property kind what was called, `tool`, `resource`, `prompt` or `completion`.
     * @property name the name in the catalog, or the URI or template the contribution declared; never one that only
     * the caller named.
     * @property namespace the namespace of the contribution.
     * @property outcome how the call ended, such as `answered`, `tool_error`, `refused` or `failed`.
     * @property duration how long it took, the wait for an approval included.
     * @since 2.3.0
     */
    public class Called internal constructor(
        public val kind: String,
        public val name: String,
        public val namespace: String,
        public val outcome: String,
        public val duration: Duration,
    ) : CatalogEvent {
        override fun toString(): String = "Called($kind, ${SafeText.text(name)}, $namespace, $outcome, $duration)"
    }

    /**
     * What serves a call threw.
     *
     * @property name the name in the catalog, or the URI or template the contribution declared.
     * @property namespace the namespace of the contribution.
     * @property failureType the simple name of the type of the failure, never its message.
     * @since 2.3.0
     */
    public class Failed internal constructor(
        public val name: String,
        public val namespace: String,
        public val failureType: String,
    ) : CatalogEvent {
        override fun toString(): String = "Failed(${SafeText.text(name)}, $namespace, ${SafeText.text(failureType)})"
    }

    /**
     * The audit could not write a record.
     *
     * @property name the name of the tool in the catalog.
     * @property failureType the simple name of the type of the failure, never its message.
     * @since 2.3.0
     */
    public class AuditFailed internal constructor(public val name: String, public val failureType: String) :
        CatalogEvent {
        override fun toString(): String = "AuditFailed(${SafeText.text(name)}, ${SafeText.text(failureType)})"
    }
}
