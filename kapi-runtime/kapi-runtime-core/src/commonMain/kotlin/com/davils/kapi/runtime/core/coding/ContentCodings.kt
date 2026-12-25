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

package com.davils.kapi.runtime.core.coding

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.ByteOutput
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.io.bytestring.ByteString

/**
 * Decodes [content], which is coded with this coding, into at most [maxBytes] bytes.
 *
 * The input is whole and in memory; its own size is the caller's limit. Decoding refuses more than [maxBytes] bytes of
 * output and the ratios and windows the defaults of [DecompressionLimits] refuse, so a small bomb never becomes a large
 * body. Safe to call from any thread.
 *
 * @receiver the coding.
 * @param content the coded bytes.
 * @param maxBytes the most bytes the decoded content may have, at least one.
 * @return the decoded bytes, or the failure: [CompressionFailure.LimitExceeded] for a body above a limit and
 * [CompressionFailure.Corrupt], [CompressionFailure.Truncated], [CompressionFailure.ChecksumMismatch],
 * [CompressionFailure.TrailingData] or [CompressionFailure.Unsupported] for one that is not what its coding says.
 * @throws com.davils.kore.core.validation.report.ValidationException if [maxBytes] is below one or above
 * [DecompressionLimits.HARD_MAXIMUM_OUTPUT_BYTES].
 * @since 2.0.0
 */
public fun ContentCoding.decoded(content: ByteString, maxBytes: Long): Outcome<ByteString, CompressionFailure> {
    val compression = compression(DecompressionLimits(maximumOutputBytes = maxBytes))
    return try {
        Outcome.Success(compression.decompress(content))
    } catch (refused: CompressionException) {
        Outcome.Failure(refused.failure)
    }
}

/**
 * Decodes what [input] reads, which is coded with this coding, and hands the decoded bytes to [consume] in pieces.
 *
 * Internal to kapi: the server decodes an upload with it, so the decoded content is never in memory as a whole. At most
 * 4 MiB of coded bytes are read ahead. The limits are those of [decoded], but pieces are handed out before a failure
 * further on is found.
 *
 * @receiver the coding.
 * @param input reads the coded bytes; what it throws passes through.
 * @param maxBytes the most bytes the decoded content may have, at least one.
 * @param consume takes a piece of at most 64 KiB; what it throws passes through.
 * @return the number of decoded bytes, or the failure, as [decoded] reports it.
 * @throws com.davils.kore.core.validation.report.ValidationException if [maxBytes] is below one or above
 * [DecompressionLimits.HARD_MAXIMUM_OUTPUT_BYTES].
 * @since 2.1.0
 */
@DavilsInternal
public suspend fun ContentCoding.decodedInPieces(
    input: ByteInput,
    maxBytes: Long,
    consume: suspend (ByteString) -> Unit,
): Outcome<Long, CompressionFailure> {
    val compression = compression(DecompressionLimits(maximumOutputBytes = maxBytes))
    var total = 0L
    var isConsuming = false
    val output = ByteOutput { from, offset, length ->
        total += length
        isConsuming = true
        consume(ByteString(data = from, startIndex = offset, endIndex = offset + length))
        isConsuming = false
    }
    return try {
        compression.decompress(input = input, output = output)
        Outcome.Success(total)
    } catch (refused: CompressionException) {
        if (isConsuming) throw refused
        Outcome.Failure(refused.failure)
    }
}

/**
 * Codes [content] with this coding at the default level of kompress.
 *
 * @receiver the coding.
 * @param content the bytes to code.
 * @return the coded bytes.
 * @since 2.0.0
 */
public fun ContentCoding.encoded(content: ByteString): ByteString =
    compression(DecompressionLimits.Default).compress(content)
