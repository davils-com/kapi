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

import com.davils.kapi.runtime.server.internal.OriginCheck
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal

/**
 * Tells whether a web page may send a request.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object RequestOrigins {
    /**
     * Checks every `Origin` of a request.
     *
     * @param request the request.
     * @param allowed the origins allowed besides the one of the server.
     * @return whether the request names no origin, the one of the server or an allowed one.
     * @since 2.3.0
     */
    public fun areAllowed(request: Request, allowed: Set<String>): Boolean {
        val listed = allowed.mapTo(mutableSetOf(), String::lowercase)
        return OriginCheck(allowed = listed, security = emptyList()).admits(request)
    }
}
