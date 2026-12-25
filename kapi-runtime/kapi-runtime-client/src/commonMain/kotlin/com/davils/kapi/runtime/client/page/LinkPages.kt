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

package com.davils.kapi.runtime.client.page

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.internal.Destinations
import com.davils.kapi.runtime.client.internal.PageStep
import com.davils.kapi.runtime.client.internal.QueryText
import com.davils.kapi.runtime.client.internal.References
import com.davils.kapi.runtime.core.header.Links
import com.davils.kapi.runtime.core.response.isSuccess
import com.davils.kore.core.failure.isolated
import io.ktor.http.Url
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val LINK: String = "link"

private const val DEFAULT_PAGES: Int = 1_000

/**
 * Pages through an operation that links each page to the next with `Link: <...>; rel="next"` of RFC 8288, as GitHub
 * and many other APIs do.
 *
 * The first page is [call]; each next page is the same call sent to the target of the `next` link, resolved against the
 * URL of the page that names it, which is the last one after a redirect. The flow ends after a page that is no
 * successful answer, names no `next` link, names a malformed one or the URL it was asked with, or after [maxPages]
 * pages. A link to another origin, and any link of a page that a redirect took to another origin, ends the flow with
 * [CallFailure.CrossOrigin], because the credentials of the call must not follow it and another origin must not choose
 * where they go; every link passes the destination policy of the client when it is sent. The flow is cold and asks for
 * a page only when the collector wants the next one.
 *
 * @receiver the client.
 * @param call the call of the first page.
 * @param maxPages the most pages, at least 1.
 * @return the exchange of every page in its order.
 * @throws IllegalArgumentException if [maxPages] is below 1.
 * @since 1.0.0
 */
public fun ApiClient.linkPages(call: Call, maxPages: Int = DEFAULT_PAGES): Flow<Exchange> {
    require(maxPages >= 1) { "A flow of pages holds at least one page" }
    return flow {
        var current: Call? = call
        var pages = 0
        while (current != null && pages < maxPages) {
            val exchange = execute(current)
            emit(exchange)
            pages += 1
            val [next, failure] = nextOf(current, exchange)
            failure?.let { found -> emit(found) }
            current = next
        }
    }
}

internal fun ApiClient.nextOf(call: Call, exchange: Exchange): PageStep {
    val answered = (exchange as? Exchange.Answered)?.takeIf { found -> found.isSuccess }
    val field = answered?.run { headers.joined(LINK) }
    val links = field?.let(Links::parseOrNull).orEmpty()
    val target = Links.find(links, Links.NEXT)?.target ?: return PageStep()
    return stepOf(call = call, page = answered?.location, target = target)
}

internal fun ApiClient.urlOf(call: Call): String? {
    val base = settings.baseUrl.takeIf(String::isNotEmpty)?.let { found -> found + call.path }
    val raw = call.destination ?: base ?: return null
    return isolated { QueryText.built(raw, call) }.getOrNull()
}

private fun ApiClient.stepOf(call: Call, page: String?, target: String): PageStep {
    val asked = urlOf(call) ?: return PageStep()
    val base = page ?: asked
    val resolved = isolated { resolvedOf(asked = asked, base = base, target = target) }
    return resolved.fold(
        onSuccess = { found -> followed(call = call, visited = setOf(asked, base), resolved = found) },
        onFailure = { _ -> PageStep() },
    )
}

private fun followed(call: Call, visited: Set<String>, resolved: Pair<String, Boolean>): PageStep {
    val [url, isSameOrigin] = resolved
    val following = url.takeIf { isSameOrigin && url !in visited }
    val crossed = Exchange.Failed(CallFailure.CrossOrigin).takeUnless { isSameOrigin }
    return PageStep(call = following?.let(call::withoutQuery), failure = crossed)
}

private fun resolvedOf(asked: String, base: String, target: String): Pair<String, Boolean> {
    val url = References.resolve(base = base, reference = target)
    val origin = Destinations.destinationOf(Url(asked))
    val isSameOrigin = listOf(base, url).all { found -> origin.isSameOrigin(Destinations.destinationOf(Url(found))) }
    return url to isSameOrigin
}
