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

import com.davils.kapi.runtime.core.coding.internal.byteInputOf
import com.davils.kapi.runtime.core.coding.internal.byteOutputOf
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import io.ktor.util.ContentEncoder
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.reader
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.CoroutineContext

/**
 * A `ContentEncoder` of Ktor for [coding] on kompress, for the `ContentEncoding` plugin of a Ktor client or the
 * `Compression` plugin of a Ktor server, on every target kapi supports.
 *
 * It codes and decodes in a coroutine of the context Ktor hands it and never chooses a dispatcher of its own. Decoding
 * is bounded by [limits]: a body that breaks a limit or is not what its coding says closes the decoded channel with a
 * `CompressionException` of kompress, so the reader of the body fails instead of seeing a cut body.
 *
 * The encoder is immutable and safe to share between threads.
 *
 * @param coding the coding.
 * @param limits the limits of decoding; the defaults of kompress, 256 MiB of output, by default.
 * @since 2.0.0
 */
public class CodingEncoder(
    public val coding: ContentCoding,
    public val limits: DecompressionLimits = DecompressionLimits.Default,
) : ContentEncoder {
    /**
     * The token of [coding], such as `gzip`.
     *
     * @since 2.0.0
     */
    override val name: String get() = coding.token

    /**
     * Codes the bytes of [source] into the returned channel.
     *
     * @param source the plain bytes.
     * @param coroutineContext the context of the coroutine that codes.
     * @return the coded bytes.
     * @since 2.0.0
     */
    override fun encode(source: ByteReadChannel, coroutineContext: CoroutineContext): ByteReadChannel {
        val compression = coding.compression(limits)
        val job = CoroutineScope(coroutineContext).writer(coroutineContext) {
            compression.compress(input = byteInputOf(source), output = byteOutputOf(channel))
        }
        return job.channel
    }

    /**
     * Returns a channel whose bytes are coded into [source].
     *
     * @param source the channel the coded bytes go to.
     * @param coroutineContext the context of the coroutine that codes.
     * @return the channel of the plain bytes.
     * @since 2.0.0
     */
    override fun encode(source: ByteWriteChannel, coroutineContext: CoroutineContext): ByteWriteChannel {
        val compression = coding.compression(limits)
        val job = CoroutineScope(coroutineContext).reader(coroutineContext) {
            compression.compress(input = byteInputOf(channel), output = byteOutputOf(source))
            source.flushAndClose()
        }
        return job.channel
    }

    /**
     * Decodes the bytes of [source] into the returned channel within [limits].
     *
     * kompress reads up to 4 MiB of coded bytes ahead, so the first plain bytes come out once [source] handed out that
     * many or ended. Do not ask for a coding of a live stream, such as server-sent events, whose items would be held
     * back until then.
     *
     * @param source the coded bytes.
     * @param coroutineContext the context of the coroutine that decodes.
     * @return the plain bytes; closed with a `CompressionException` of kompress when [source] is refused.
     * @since 2.0.0
     */
    override fun decode(source: ByteReadChannel, coroutineContext: CoroutineContext): ByteReadChannel {
        val compression = coding.compression(limits)
        val job = CoroutineScope(coroutineContext).writer(coroutineContext) {
            compression.decompress(input = byteInputOf(source), output = byteOutputOf(channel))
        }
        return job.channel
    }

    override fun equals(other: Any?): Boolean =
        other is CodingEncoder && coding == other.coding && limits == other.limits

    override fun hashCode(): Int = listOf(coding, limits).hashCode()

    override fun toString(): String = "CodingEncoder($coding, $limits)"
}
