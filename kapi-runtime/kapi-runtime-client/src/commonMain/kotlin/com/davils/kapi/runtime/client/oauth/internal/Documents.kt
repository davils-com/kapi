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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kapi.runtime.client.internal.Texts
import com.davils.kapi.runtime.client.oauth.DiscoveryFailure
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap

private const val OK: Int = 200

internal class Documents(private val transport: OAuthHttp) {
    suspend fun <T> firstOf(
        places: List<String>,
        read: (String) -> Outcome<T, DiscoveryFailure>,
    ): Outcome<T, DiscoveryFailure> {
        var outcome: Outcome<T, DiscoveryFailure> = Outcome.Failure(DiscoveryFailure.Missing)
        val left = places.iterator()
        while (outcome is Outcome.Failure && left.hasNext()) {
            val next = at(left.next()).flatMap(read)
            val isMissing = (next as? Outcome.Failure)?.failure == DiscoveryFailure.Missing
            outcome = next.takeUnless { isMissing } ?: outcome
        }
        return outcome
    }

    private suspend fun at(url: String): Outcome<String, DiscoveryFailure> {
        if (!Texts.isProtectedPage(url)) return Outcome.Failure(DiscoveryFailure.Refused)
        return when (val reply = transport.get(url)) {
            is Reply.Answered -> contentOf(reply)
            is Reply.Failed -> Outcome.Failure(failureOf(reply))
        }
    }

    private fun contentOf(reply: Reply.Answered): Outcome<String, DiscoveryFailure> {
        if (reply.status != OK) return Outcome.Failure(DiscoveryFailure.Missing)
        return Outcome.Success(reply.content)
    }

    companion object {
        fun failureOf(reply: Reply.Failed): DiscoveryFailure =
            DiscoveryFailure.Unreachable.takeIf { reply.isPassing } ?: DiscoveryFailure.Refused
    }
}
