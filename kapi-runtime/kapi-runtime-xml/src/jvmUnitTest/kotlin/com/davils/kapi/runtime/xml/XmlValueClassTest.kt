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

package com.davils.kapi.runtime.xml

import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.xml.fixture.Numbered
import com.davils.kapi.runtime.xml.fixture.Serial
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString

private val codec: XmlCodec = xmlCodec()

class XmlValueClassTest : FunSpec({
    test("an unsigned number in a value class is written and read in its whole range") {
        val order = Numbered(Serial(ULong.MAX_VALUE))
        val content = codec.encode(Numbered.serializer(), order)

        content.decodeToString() shouldContain "<id>18446744073709551615</id>"
        codec.decode(Numbered.serializer(), content) shouldBe Decoding.Decoded(order)
    }

    test("a number that does not fit the type in a value class is refused") {
        val content = "<Numbered><id>-1</id></Numbered>".encodeToByteString()

        codec.decode(Numbered.serializer(), content).shouldBeInstanceOf<Decoding.Failed>()
    }
})
