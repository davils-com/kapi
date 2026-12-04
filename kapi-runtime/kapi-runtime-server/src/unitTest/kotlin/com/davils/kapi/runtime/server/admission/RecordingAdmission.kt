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

internal class RecordingAdmission(private val decide: (Operation) -> AdmissionDecision) : OperationAdmission {
    val seen: MutableList<Triple<Operation, Headers, Peer>> = mutableListOf()

    override suspend fun admit(operation: Operation, headers: Headers, peer: Peer): AdmissionDecision {
        seen += Triple(operation, headers, peer)
        return decide(operation)
    }
}
