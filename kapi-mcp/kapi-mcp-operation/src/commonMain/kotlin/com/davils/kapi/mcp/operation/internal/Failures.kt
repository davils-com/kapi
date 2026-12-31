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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

internal object Failures {
    fun reasonOf(failure: CallFailure): String = when (failure) {
        is CallFailure.ParameterRefused -> "The argument ${SafeText.text(failure.parameter)} cannot be sent"

        is CallFailure.PathRefused -> "The argument ${SafeText.text(failure.parameter)} cannot be part of the path"

        is CallFailure.TimedOut -> "The operation did not answer in time"

        is CallFailure.TooLarge -> "The answer of the operation is larger than ${failure.limit} bytes"

        is CallFailure.Unreachable, is CallFailure.Aborted -> "The API of the operation cannot be reached"

        is CallFailure.Rejected,
        is CallFailure.Unsent,
        is CallFailure.CredentialMissing,
        is CallFailure.CredentialMalformed,
        is CallFailure.BaseUrlMissing,
        is CallFailure.DestinationRefused,
        is CallFailure.TooManyRedirects,
        is CallFailure.CrossOrigin,
        is CallFailure.Framing,
        is CallFailure.Encoding,
        is CallFailure.ChannelsNotInstalled,
        is CallFailure.ChannelFramesUnbounded,
        is CallFailure.ChannelQueuesUnbounded,
        is CallFailure.ChannelSettingRefused,
        is CallFailure.HandshakeRefused,
        -> "The operation could not be called"
    }
}
