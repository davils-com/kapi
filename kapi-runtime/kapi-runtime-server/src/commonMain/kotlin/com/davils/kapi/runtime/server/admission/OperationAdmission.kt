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

import com.davils.kapi.runtime.core.response.Headers
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.request.Peer

/**
 * Decides whether a server takes on a request of an operation at all, before it reads the body, such as an adaptive
 * concurrency limit, load shedding by [Operation.criticality] or the rejection of a request whose deadline has
 * passed; set with [com.davils.kapi.runtime.server.ServerSettingsBuilder.admission].
 *
 * The server asks the admission first for every request of an operation it serves, once the header fields passed the
 * limits of [com.davils.kapi.runtime.server.ServerLimits] and before the body is read, the request is authorized or
 * any other limit of the server applies. A request it rejects costs the server no more than its header fields: the
 * server answers it with the status and header fields of [AdmissionDecision.Rejected] and a problem with the code
 * [com.davils.kapi.runtime.server.problem.ServerCodes.NOT_ADMITTED]. A request it admits holds its
 * [AdmissionPermit] until the reply is written; the server then ends the permit exactly once, with
 * [AdmissionPermit.complete] or, when the exchange is cancelled or fails first, with [AdmissionPermit.release].
 *
 * The admission is code of the application and runs contained: what it throws, other than the cancellation of the
 * request, is answered with status 500 and the code [com.davils.kapi.runtime.server.problem.ServerCodes.INTERNAL],
 * so a failing admission refuses the request instead of letting it pass. The header fields and the peer come from the
 * caller and are untrusted, and no principal is known yet, since nothing is authorized at this point; an admission
 * must never raise what a caller may do because of what the caller claims. The server waits for the answer, so an
 * admission should decide at once instead of waiting for capacity, and it is called from many coroutines at once.
 * WebSocket channels are not admitted through it.
 *
 * @since 1.3.0
 */
public fun interface OperationAdmission {
    /**
     * Decides about a request of [operation].
     *
     * @param operation the operation the request was routed to, with its [Operation.criticality] and
     * [Operation.isStreaming].
     * @param headers the header fields of the request, with the credentials and the sensitive fields of the server
     * masked in their `toString`.
     * @param peer the address and the verified certificates of the other end of the connection.
     * @return whether the request is admitted, and with which permit.
     * @since 1.3.0
     */
    public suspend fun admit(operation: Operation, headers: Headers, peer: Peer): AdmissionDecision
}
