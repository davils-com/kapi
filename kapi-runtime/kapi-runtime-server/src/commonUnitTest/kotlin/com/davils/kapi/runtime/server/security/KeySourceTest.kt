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

package com.davils.kapi.runtime.server.security

import com.davils.kapi.runtime.server.fixture.crypto
import com.davils.kontinuity.core.environment
import com.davils.krypt.jose.JoseKey
import com.davils.krypt.jose.jwk.JsonWebKeys
import com.davils.krypt.jose.jwk.JwkSet
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val MOST_FETCHES: Int = 3

class KeySourceTest : FunSpec({
    coroutineTestScope = true

    test("a cached source asks its source once within the lifetime and again after it") {
        val key = JoseKey.Secret(crypto.keys.generateSecret(), keyId = "k1")
        val source = CountingSource { listOf(key) }
        val time = environment { timeSource = testCoroutineScheduler.timeSource }
        val cached = KeySource.cached(source = source, lifetime = 1.minutes, environment = time)

        cached.keys() shouldBe listOf(key)
        cached.keys() shouldBe listOf(key)
        source.fetches shouldBe 1
        delay(1.minutes + 1.seconds)
        cached.keys() shouldBe listOf(key)
        source.fetches shouldBe 2
    }

    test("a cached source keeps no failure") {
        val source = CountingSource { fetches ->
            check(fetches > 1) { "down" }
            emptyList()
        }
        val cached = KeySource.cached(source)

        shouldThrow<IllegalStateException> { cached.keys() }
        cached.keys() shouldBe emptyList()
        source.fetches shouldBe 2
    }

    test("a cached source hands out its last keys for an hour while its source fails") {
        val key = JoseKey.Secret(crypto.keys.generateSecret(), keyId = "k1")
        val source = CountingSource { fetches ->
            check(fetches == 1) { "down" }
            listOf(key)
        }
        val time = environment { timeSource = testCoroutineScheduler.timeSource }
        val cached = KeySource.cached(source = source, lifetime = 1.minutes, environment = time)

        cached.keys() shouldBe listOf(key)
        delay(2.minutes)
        cached.keys() shouldBe listOf(key)
        source.fetches shouldBe 2
        delay(1.hours)
        shouldThrow<IllegalStateException> { cached.keys() }
    }

    test("a cached source asks again for an unknown key id, at most once in 30 seconds") {
        val keys = List(MOST_FETCHES) { index -> JoseKey.Secret(crypto.keys.generateSecret(), keyId = "k$index") }
        val source = CountingSource { fetches -> listOf(keys[fetches - 1]) }
        val time = environment { timeSource = testCoroutineScheduler.timeSource }
        val cached = KeySource.cached(source = source, environment = time)

        cached.keysFor("k0") shouldBe listOf(keys[0])
        source.fetches shouldBe 1
        cached.keysFor("k1") shouldBe listOf(keys[1])
        cached.keys() shouldBe listOf(keys[1])
        cached.keysFor("k2") shouldBe listOf(keys[1])
        source.fetches shouldBe 2
        delay(31.seconds)
        cached.keysFor("k2") shouldBe listOf(keys[2])
    }

    test("a cached source keeps its keys when it fails while it is asked for an unknown key id") {
        val key = JoseKey.Secret(crypto.keys.generateSecret(), keyId = "k1")
        val source = CountingSource { fetches ->
            check(fetches == 1) { "down" }
            listOf(key)
        }
        val time = environment { timeSource = testCoroutineScheduler.timeSource }
        val cached = KeySource.cached(source = source, environment = time)

        cached.keysFor("k2") shouldBe listOf(key)
        source.fetches shouldBe 2
        cached.keysFor("k1") shouldBe listOf(key)
        source.fetches shouldBe 2
    }

    test("a source that does not cache answers for an unknown key id with all its keys") {
        val key = JoseKey.Secret(crypto.keys.generateSecret(), keyId = "k1")

        KeySource.of(listOf(key)).keysFor("k2") shouldBe listOf(key)
    }

    test("a key set that cannot be read or holds no usable key fails and is not kept") {
        val webKeys = JsonWebKeys(crypto)
        val key = webKeys.of(crypto.keys.generateSecret(), keyId = "k1")
        val valid = JwkSet(listOf(key)).encode()
        val answers = listOf("<html>503 Service Unavailable</html>", "", """{"keys":[]}""", valid)
        val answer = answers.iterator()
        val cached = KeySource.cached(KeySource.jwks(webKeys) { answer.next() })

        repeat(answers.size - 1) { shouldThrow<IllegalStateException> { cached.keys() } }
        cached.keys().single().keyId shouldBe "k1"
    }

    test("a cached source refuses a lifetime that is not positive and finite") {
        shouldThrow<IllegalArgumentException> { KeySource.cached(KeySource.of(emptyList()), lifetime = Duration.ZERO) }
        shouldThrow<IllegalArgumentException> {
            KeySource.cached(KeySource.of(emptyList()), lifetime = Duration.INFINITE)
        }
    }
})
