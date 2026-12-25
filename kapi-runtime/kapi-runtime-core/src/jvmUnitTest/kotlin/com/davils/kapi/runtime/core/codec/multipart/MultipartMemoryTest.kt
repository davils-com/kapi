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

package com.davils.kapi.runtime.core.codec.multipart

import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import com.sun.management.ThreadMXBean
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.ByteString
import java.lang.management.ManagementFactory

private const val LARGE: Int = 262_144

private const val SMALL_PARTS: Int = 99

private val boundary: Boundary = Boundary("b")

private fun partOf(size: Int): MultipartPart = MultipartPart(
    headers = listOf("Content-Disposition" to "form-data; name=\"part\""),
    content = ByteString(ByteArray(size)),
)

private fun allocatedBy(parts: List<MultipartPart>): Long {
    val threads = ManagementFactory.getThreadMXBean().shouldBeInstanceOf<ThreadMXBean>()
    val body = MultipartFormData.encode(parts, boundary)
    val before = threads.currentThreadAllocatedBytes
    val decoded = MultipartFormData.decode(body, boundary)
    val allocated = threads.currentThreadAllocatedBytes - before
    decoded.map(List<MultipartPart>::size) shouldBe Outcome.Success(parts.size)
    return allocated
}

class MultipartMemoryTest : FunSpec({
    test("many parts before a large one take no more memory than the large one alone") {
        val large = partOf(LARGE)
        val small = List(SMALL_PARTS) { partOf(1) }
        allocatedBy(small + large)
        val most = allocatedBy(listOf(large)) * 2

        allocatedBy(small + large) shouldBeLessThan most
        allocatedBy(listOf(large) + small) shouldBeLessThan most
    }
})
