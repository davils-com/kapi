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

import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.internal.LocalRunner
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome

/**
 * Runs operations inside the process, with every check a request over HTTP goes through: admission, limits of callers
 * and of requests at once, authorization, the reading of the input and telemetry.
 *
 * Shares the limits of an operation with the route that serves the same [Operation] over HTTP.
 *
 * @param server the server whose settings apply.
 * @param routes the operations.
 * @param schemes under which scheme of the origin each scheme of an operation is checked; an operation with a scheme
 * that is not listed is refused.
 * @since 2.3.0
 */
@DavilsInternal
public class LocalRoutes(server: ApiServer, routes: Routes, schemes: Map<String, String>) {
    private val runners: Map<String, LocalRunner> = routes.operations.associate { operation ->
        operation.name to LocalRunner(server, operation, schemes.toMap())
    }

    /**
     * Runs an operation for the [LocalOrigin] of the coroutine.
     *
     * @param request the request.
     * @param maxBytes the largest body the caller takes.
     * @return the reply with its body in memory, or why there is none.
     * @since 2.3.0
     */
    public suspend fun serve(request: LocalRequest, maxBytes: Int): Outcome<LocalReply, LocalFailure> {
        val runner = runners[request.operation]?.takeIf { found -> found.takes(request) }
        if (runner == null) return Outcome.Failure(LocalFailure.Unknown)
        return runner.serve(request, maxBytes)
    }
}
