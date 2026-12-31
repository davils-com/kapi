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

package com.davils.kapi.runtime.server.local

import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.principal.Principal
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Who a [LocalRequest] is sent for, as an element of the coroutine that sends it.
 *
 * @since 2.3.0
 */
@DavilsInternal
public sealed class LocalOrigin : AbstractCoroutineContextElement(Key) {
    /**
     * The caller of an operation that arrived over HTTP. Its credential is checked again for the scopes of every
     * operation it leads to.
     *
     * @property request the request that arrived.
     * @param security how the operation that took [request] is secured.
     * @since 2.3.0
     */
    public class Arrived(public val request: Request, security: List<List<SchemeUse>>) : LocalOrigin() {
        /**
         * How the operation that took [request] is secured.
         *
         * @since 2.3.0
         */
        public val security: List<List<SchemeUse>> = security.immutableList()

        override fun toString(): String = "Arrived($request)"
    }

    /**
     * A caller the application vouches for, such as the user who started the process.
     *
     * @property principal the caller.
     * @param scopes what the caller may do.
     * @since 2.3.0
     */
    public class Vouched(public val principal: Principal, scopes: Set<String>) : LocalOrigin() {
        /**
         * What the caller may do.
         *
         * @since 2.3.0
         */
        public val scopes: Set<String> = scopes.immutableSet()

        override fun toString(): String = "Vouched($principal)"
    }

    /**
     * Finds the origin in a coroutine.
     *
     * @since 2.3.0
     */
    public companion object Key : CoroutineContext.Key<LocalOrigin>
}
