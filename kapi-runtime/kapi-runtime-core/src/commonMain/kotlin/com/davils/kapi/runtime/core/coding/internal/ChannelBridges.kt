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

package com.davils.kapi.runtime.core.coding.internal

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.ByteOutput
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.io.IOException

private const val BROKEN: String = "The coded content broke before its end"

internal fun byteInputOf(channel: ByteReadChannel): ByteInput = ByteInput { into, offset, length ->
    val count = channel.readAvailable(buffer = into, offset = offset, length = length)
    val cause = channel.closedCause?.takeIf { count < 0 }
    cause?.let { failure -> throw IOException(BROKEN, failure) }
    count
}

internal fun byteOutputOf(channel: ByteWriteChannel): ByteOutput = ByteOutput { from, offset, length ->
    channel.writeFully(from, startIndex = offset, endIndex = offset + length)
    channel.flush()
}
