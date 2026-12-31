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

package com.davils.kapi.mcp.client.event

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.question.QuestionKind
import com.davils.konfetti.core.Event
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * What happens to a connection to a server elsewhere. No event holds an argument, a result or a secret. Every event
 * names the server the way the application does.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface ConnectionEvent : Event {
    /**
     * The name the application gave the server.
     *
     * @since 2.3.0
     */
    public val server: String

    /**
     * A connection was opened, or opened again.
     *
     * @property protocolVersion the version of the protocol both sides speak.
     * @since 2.3.0
     */
    public class Opened internal constructor(override val server: String, public val protocolVersion: String) :
        ConnectionEvent {
        override fun toString(): String = "Opened(${SafeText.text(server)}, ${SafeText.text(protocolVersion)})"
    }

    /**
     * A connection could not be opened.
     *
     * @property failure why.
     * @since 2.3.0
     */
    public class NotOpened internal constructor(override val server: String, public val failure: RemoteFailure) :
        ConnectionEvent {
        override fun toString(): String = "NotOpened(${SafeText.text(server)}, $failure)"
    }

    /**
     * The server ended a connection. The next question opens it again.
     *
     * @since 2.3.0
     */
    public class Lost internal constructor(override val server: String) : ConnectionEvent {
        override fun toString(): String = "Lost(${SafeText.text(server)})"
    }

    /**
     * The application closed a connection.
     *
     * @since 2.3.0
     */
    public class Closed internal constructor(override val server: String) : ConnectionEvent {
        override fun toString(): String = "Closed(${SafeText.text(server)})"
    }

    /**
     * Something the server offers was left out, because it is not usable.
     *
     * @property kind what it is.
     * @property name its name, in the words of the server.
     * @property reason what is wrong with it.
     * @since 2.3.0
     */
    public class LeftOut internal constructor(
        override val server: String,
        public val kind: DefinitionKind,
        public val name: String,
        public val reason: String,
    ) : ConnectionEvent {
        override fun toString(): String =
            "LeftOut(${SafeText.text(server)}, $kind, ${SafeText.text(name)}, ${SafeText.text(reason)})"
    }

    /**
     * Something the server offers is blocked, because nobody approved what the server says about it now.
     *
     * @property kind what it is.
     * @property name its name, in the words of the server.
     * @property isNew whether it was never approved; otherwise it changed after it was.
     * @since 2.3.0
     */
    public class Blocked internal constructor(
        override val server: String,
        public val kind: DefinitionKind,
        public val name: String,
        public val isNew: Boolean,
    ) : ConnectionEvent {
        override fun toString(): String =
            "Blocked(${SafeText.text(server)}, $kind, ${SafeText.text(name)}, isNew=$isNew)"
    }

    /**
     * Somebody logged in at the server.
     *
     * @property issuer who vouches for them.
     * @since 2.3.0
     */
    public class LoggedIn internal constructor(override val server: String, public val issuer: String) :
        ConnectionEvent {
        override fun toString(): String = "LoggedIn(${SafeText.text(server)}, ${SafeText.text(issuer)})"
    }

    /**
     * A login at the server did not succeed.
     *
     * @property step where it ended.
     * @since 2.3.0
     */
    public class LoginFailed internal constructor(override val server: String, public val step: LoginStep) :
        ConnectionEvent {
        override fun toString(): String = "LoginFailed(${SafeText.text(server)}, $step)"
    }

    /**
     * A store of the application failed, so it was treated as empty and nothing new was kept.
     *
     * @property store which one.
     * @property failureType the class of the failure.
     * @since 2.3.0
     */
    public class StoreFailed internal constructor(
        override val server: String,
        public val store: StoreKind,
        public val failureType: String,
    ) : ConnectionEvent {
        override fun toString(): String = "StoreFailed(${SafeText.text(server)}, $store, ${SafeText.text(failureType)})"
    }

    /**
     * The connection hears what the server says by itself, because somebody listens.
     *
     * @since 2.3.0
     */
    public class Listening internal constructor(override val server: String) : ConnectionEvent {
        override fun toString(): String = "Listening(${SafeText.text(server)})"
    }

    /**
     * Somebody listens, but the connection does not hear the server. If the reason may pass, it tries again.
     *
     * @property failure why.
     * @since 2.3.0
     */
    public class ListeningFailed internal constructor(override val server: String, public val failure: RemoteFailure) :
        ConnectionEvent {
        override fun toString(): String = "ListeningFailed(${SafeText.text(server)}, $failure)"
    }

    /**
     * A server asked for something before it finished a call. The event tells neither the question nor the answer.
     *
     * @property kind what it asked for.
     * @property isAnswered whether the application gave an answer in time, which may be a refusal.
     * @since 2.3.0
     */
    public class Asked internal constructor(
        override val server: String,
        public val kind: QuestionKind,
        public val isAnswered: Boolean,
    ) : ConnectionEvent {
        override fun toString(): String = "Asked(${SafeText.text(server)}, $kind, isAnswered=$isAnswered)"
    }
}
