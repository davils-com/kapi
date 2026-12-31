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

package com.davils.kapi.mcp.client.listening

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * What a connection tells whoever listens to a server.
 *
 * @since 2.3.0
 */
public sealed interface ServerChange {
    /**
     * The connection hears the server from now on. What was asked before may be outdated: it is the first thing a
     * listener is told, and it is told again whenever the connection was deaf for a while.
     *
     * @since 2.3.0
     */
    public data object Listening : ServerChange

    /**
     * What the server offers changed. The next question for it asks the server.
     *
     * @property kind what changed.
     * @since 2.3.0
     */
    public class Definitions(public val kind: DefinitionKind) : ServerChange {
        override fun equals(other: Any?): Boolean = other is Definitions && kind == other.kind

        override fun hashCode(): Int = kind.hashCode()

        override fun toString(): String = "Definitions($kind)"
    }

    /**
     * The contents of a resource changed. The next question for it asks the server.
     *
     * @property uri the URI of the resource, which may be one below a resource that was listened to. It is that
     * resource itself if more of them changed than the connection remembers.
     * @since 2.3.0
     */
    public class Contents(public val uri: String) : ServerChange {
        override fun equals(other: Any?): Boolean = other is Contents && uri == other.uri

        override fun hashCode(): Int = uri.hashCode()

        @OptIn(DavilsInternal::class)
        override fun toString(): String = "Contents(${SafeText.quoted(uri)})"
    }

    /**
     * The connection does not hear the server at the moment and tries again.
     *
     * @property failure why.
     * @since 2.3.0
     */
    public class Interrupted(public val failure: RemoteFailure) : ServerChange {
        override fun equals(other: Any?): Boolean = other is Interrupted && failure == other.failure

        override fun hashCode(): Int = failure.hashCode()

        override fun toString(): String = "Interrupted($failure)"
    }

    /**
     * The connection does not listen any more, and nothing follows.
     *
     * @property failure why, such as [RemoteFailure.Unsupported] for a server that tells of nothing.
     * @since 2.3.0
     */
    public class Ended(public val failure: RemoteFailure) : ServerChange {
        override fun equals(other: Any?): Boolean = other is Ended && failure == other.failure

        override fun hashCode(): Int = failure.hashCode()

        override fun toString(): String = "Ended($failure)"
    }
}
