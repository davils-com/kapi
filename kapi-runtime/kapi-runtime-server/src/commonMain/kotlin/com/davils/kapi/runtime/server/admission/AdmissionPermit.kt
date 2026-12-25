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

package com.davils.kapi.runtime.server.admission

import kotlin.time.Duration

/**
 * The capacity an [OperationAdmission] granted one request, held until the reply is written.
 *
 * The server ends a permit exactly once: with [complete] once the reply was handed to Ktor, or with [release] when
 * the exchange ends any other way, such as the cancellation of the request or a connection that broke while the
 * reply was written. Both are code of the application: they run contained, a failure of either is dropped, and they
 * must neither block nor suspend, since they run on the coroutine that serves the request. A permit is called from
 * the coroutine of its own request only.
 *
 * @since 1.3.0
 */
public interface AdmissionPermit {
    /**
     * Ends the permit of a request whose reply was written.
     *
     * The handler time is what a limiter should learn from: it excludes the time the request waited for its body, the
     * checks of the server and the writing of the reply, and is zero when the server answered without calling the
     * handler, such as for a request that was not authorized, or when the handler answered an invalid one with
     * [Input.refused][com.davils.kapi.runtime.server.request.Input.refused].
     *
     * @param handlerDuration how long the handler of the operation ran, never negative.
     * @param status the status of the reply, from 100 to 599.
     * @since 1.3.0
     */
    public fun complete(handlerDuration: Duration, status: Int)

    /**
     * Ends the permit of a request whose reply was never written, such as one that was cancelled.
     *
     * @since 1.3.0
     */
    public fun release()
}
