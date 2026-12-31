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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

@OptIn(DavilsInternal::class)
internal object FailureTexts {
    fun of(server: String, failure: RemoteFailure): String = SafeText.text(server) +
        " " +
        when (failure) {
            is RemoteFailure.Unreachable -> "cannot be reached. Whether it did anything is unknown."
            is RemoteFailure.SecretMissing -> "cannot be asked, because a secret of the application is missing."
            is RemoteFailure.LoginRequired -> "needs a login."
            is RemoteFailure.Forbidden -> "does not allow this."
            is RemoteFailure.Rejected -> "answered with the status ${failure.status}."
            is RemoteFailure.Refused -> "refused: ${SafeText.text(failure.message)}"
            is RemoteFailure.Malformed -> "gave an answer that cannot be read."
            is RemoteFailure.NotOffered -> "does not offer this any more."
            is RemoteFailure.Blocked -> "changed this, and nobody approved the change yet."
            RemoteFailure.TimedOut -> "took too long. Whether it did anything is unknown."
            RemoteFailure.Closed -> "is no longer connected."
            RemoteFailure.Unsupported -> "asks for something the application does not support."
        }
}
