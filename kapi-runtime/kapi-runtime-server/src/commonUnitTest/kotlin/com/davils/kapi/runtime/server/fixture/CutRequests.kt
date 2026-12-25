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

package com.davils.kapi.runtime.server.fixture

import com.davils.kapi.runtime.server.request.Input

private const val MISSING: Int = 100

internal const val CUT_PART: String = "name=first&text=the+rest+never+arr"

private const val MULTIPART: String = "multipart/form-data; boundary=b"

private const val OCTETS: String = "application/octet-stream"

private const val CRLF: String = "\r\n"

private val multipart: String =
    listOf("--b", """Content-Disposition: form-data; name="a"""", "", "first", "--b--", "").joinToString(CRLF)

internal val bodyReaders: List<Triple<String, String, suspend (Input) -> Any?>> = listOf(
    Triple(first = OCTETS, second = CUT_PART) { input -> input.bytes(isRequired = true) },
    Triple(first = "text/plain", second = CUT_PART) { input -> input.bytes(isRequired = true) },
    Triple(first = "application/x-www-form-urlencoded", second = CUT_PART) { input -> input.bytes(isRequired = true) },
    Triple(first = MULTIPART, second = multipart) { input -> input.parts(isRequired = true) },
    Triple(first = OCTETS, second = CUT_PART) { input -> input.upload(isRequired = true)?.read { } },
    Triple(first = MULTIPART, second = multipart) { input -> input.multipart(isRequired = true)?.read { } },
)

internal fun cutRequest(type: String, part: String): String = listOf(
    "POST $PROBE HTTP/1.1",
    "Host: localhost",
    "Content-Type: $type",
    "Content-Length: ${part.length + MISSING}",
    "",
    part,
).joinToString(CRLF)
