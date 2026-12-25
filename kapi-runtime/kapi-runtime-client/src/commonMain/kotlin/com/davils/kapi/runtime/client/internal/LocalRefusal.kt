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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange

internal object LocalRefusal {
    fun isLocal(exchange: Exchange): Boolean {
        val failure = (exchange as? Exchange.Failed)?.failure ?: return false
        return failure == CallFailure.BaseUrlMissing ||
            failure == CallFailure.CredentialMissing ||
            failure is CallFailure.CredentialMalformed ||
            failure is CallFailure.DestinationRefused ||
            failure is CallFailure.ParameterRefused ||
            failure is CallFailure.PathRefused ||
            failure is CallFailure.Aborted ||
            failure is CallFailure.Unsent
    }
}
