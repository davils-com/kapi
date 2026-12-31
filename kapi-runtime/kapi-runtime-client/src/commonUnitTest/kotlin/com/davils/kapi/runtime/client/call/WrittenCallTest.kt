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

package com.davils.kapi.runtime.client.call

import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val PETS: String = "/pets"

private fun written(method: String = "POST", block: CallBuilder.() -> Unit): WrittenCall? =
    WrittenCall.ofOrNull(apiCall(operation = "o", method = method, configure = block))

class WrittenCallTest : FunSpec({
    test("a call is written as HTTP carries it") {
        val call = written {
            path(PETS)
            query(name = "a b", value = "c&d")
            header(name = "X-Trace", value = "t")
            accept(MediaRange.of("application/json"))
            accept(MediaRange.of("text/plain"))
            body(MediaType.Json, "{}".encodeToByteString())
        }.shouldNotBeNull()
        call.method shouldBe "POST"
        call.path shouldBe PETS
        call.rawQuery shouldBe "a%20b=c%26d"
        call.content shouldBe "{}".encodeToByteString()
        call.headers shouldBe listOf(
            "X-Trace" to "t",
            "Accept" to "application/json, text/plain",
            "Content-Type" to "application/json",
        )
        call.toString() shouldBe "WrittenCall(POST, /pets)"
    }

    test("a call with nothing in it has no query and no body") {
        val call = written(method = "GET") { path(PETS) }.shouldNotBeNull()
        call.rawQuery shouldBe null
        call.content shouldBe ByteString()
        call.headers shouldBe emptyList()
    }

    test("a call that carries a key keeps it") {
        val call = written {
            path(PETS)
            idempotencyKey()
        }.shouldNotBeNull()
        call.headers.single().first shouldBe "Idempotency-Key"
    }

    test("a call that cannot be kept is not written") {
        written {
            path(PETS)
            upload(MediaType.Json, emptyFlow())
        } shouldBe null
        written { refuse(CallFailure.Rejected("no")) } shouldBe null
    }
})
