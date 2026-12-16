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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.server.fixture.JSON
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.GZIPOutputStream

private const val NOTE: String = """{"text":"a"}"""

private fun codedBy(stream: (OutputStream) -> OutputStream): ByteArray {
    val out = ByteArrayOutputStream()
    stream(out).use { coded -> coded.write(NOTE.encodeToByteArray()) }
    return out.toByteArray()
}

class ZipInteropTest : FunSpec({
    test("a body coded by java.util.zip is inflated by kompress as gzip and as deflate") {
        val operation = probe { input -> input.body(deserializer = Note.serializer(), isRequired = true) }
        val bodies = mapOf("gzip" to codedBy(::GZIPOutputStream), "deflate" to codedBy(::DeflaterOutputStream))

        probing(operation) {
            bodies.forEach { [coding, body] ->
                val response = client.post(PROBE) {
                    header(key = "Content-Type", value = JSON)
                    header(key = "Content-Encoding", value = coding)
                    setBody(body)
                }

                response.bodyAsText() shouldBe Note("a").toString()
            }
        }
    }
})
