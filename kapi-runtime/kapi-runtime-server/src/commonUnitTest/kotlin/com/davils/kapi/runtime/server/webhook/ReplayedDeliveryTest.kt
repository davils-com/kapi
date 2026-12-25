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

package com.davils.kapi.runtime.server.webhook

import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.crypto
import com.davils.kapi.runtime.server.fixture.requestOf
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.testing.TestClock
import com.davils.krypt.core.algorithm.KeyType
import com.davils.krypt.core.algorithm.SignatureAlgorithm
import com.davils.krypt.primitive.key.PrivateKey
import com.davils.krypt.primitive.key.SecretKey
import com.davils.krypt.primitive.signature.SignatureFormat
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val CREATED: Long = 1_800_000_000L

private const val HALF: Int = 32

private const val BITS: Int = 8

private const val BYTE: Int = 0xFF

private const val ORDER: String = "ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551"

private const val EXPIRES: Long = CREATED + 30L

private val components: Set<String> = setOf("@path")

private fun parametersOf(keyId: String): String = """("@path");created=$CREATED;expires=$EXPIRES;keyid="$keyId""""

private fun baseOf(keyId: String): ByteString {
    val lines = listOf(""""@path": $PROBE""", """"@signature-params": ${parametersOf(keyId)}""")
    return lines.joinToString("\n").encodeToByteString()
}

private suspend fun hmac(key: SecretKey, keyId: String): ByteString = crypto.macs.mac(key, baseOf(keyId))

private suspend fun ecdsa(key: PrivateKey, keyId: String): ByteString = crypto.signatures.sign(
    key = key,
    data = baseOf(keyId),
    algorithm = SignatureAlgorithm.EcdsaSha256,
    format = SignatureFormat.Raw,
)

private fun signedBy(vararg signatures: Pair<String, ByteString>): Request {
    val inputs = signatures.map { [keyId, _] -> "$keyId=${parametersOf(keyId)}" }
    val values = signatures.map { [keyId, bytes] -> "$keyId=:${Base64.encode(bytes.toByteArray())}:" }
    return requestOf(headers = mapOf("Signature-Input" to inputs, "Signature" to values))
}

private fun twinOf(signature: ByteString): ByteString {
    val bytes = signature.toByteArray()
    val order = ORDER.hexToByteArray()
    var borrow = 0
    for (index in HALF - 1 downTo 0) {
        val difference = (order[index].toInt() and BYTE) - (bytes[HALF + index].toInt() and BYTE) - borrow
        borrow = (difference shr BITS) and 1
        bytes[HALF + index] = difference.toByte()
    }
    return ByteString(bytes)
}

private fun verifierOf(clock: TestClock, vararg keys: Pair<String, VerificationKey>): MessageSignatureVerifier {
    val known = keys.toMap()
    val seen = mutableMapOf<ByteString, Instant>()
    return MessageSignatureVerifier(
        keys = known::get,
        crypto = crypto,
        policy = signaturePolicy {
            this.clock = clock
            requiredComponents = components
            replays = ReplayGuard { signature, until ->
                val isUnused = seen[signature]?.let { remembered -> remembered <= clock.now() } ?: true
                seen[signature] = until
                isUnused
            }
        },
    )
}

class ReplayedDeliveryTest : FunSpec({
    val replayed = Verdict.Refused("The signature of the delivery was accepted before")

    test("a delivery is not accepted again with another of its valid signatures") {
        val old = crypto.keys.generateSecret()
        val new = crypto.keys.generateSecret()
        val verifier = verifierOf(
            TestClock(Instant.fromEpochSeconds(CREATED)),
            "old" to VerificationKey.Shared(old),
            "new" to VerificationKey.Shared(new),
        )
        val first = "old" to hmac(old, keyId = "old")
        val second = "new" to hmac(new, keyId = "new")

        verifier.verify(signedBy(first, second), ByteString()) shouldBe Verdict.Accepted
        verifier.verify(signedBy(second), ByteString()) shouldBe replayed
        verifier.verify(signedBy(first), ByteString()) shouldBe replayed
    }

    test("a delivery is not accepted while the key of another of its signatures cannot be found") {
        val key = crypto.keys.generateSecret()
        val known = mapOf("k" to VerificationKey.Shared(key))
        val both = signedBy("k" to hmac(key, keyId = "k"), "lost" to hmac(key, keyId = "lost"))
        val find = SignatureKeyResolver { id -> known[id] ?: error("The keys are out of reach") }
        val guarded = signaturePolicy {
            clock = TestClock(Instant.fromEpochSeconds(CREATED))
            requiredComponents = components
            replays = ReplayGuard { _, _ -> true }
        }
        val open = signaturePolicy {
            clock = TestClock(Instant.fromEpochSeconds(CREATED))
            requiredComponents = components
        }

        shouldThrow<IllegalStateException> {
            MessageSignatureVerifier(keys = find, crypto = crypto, policy = guarded).verify(both, ByteString())
        }
        MessageSignatureVerifier(keys = find, crypto = crypto, policy = open).verify(both, ByteString()) shouldBe
            Verdict.Accepted
    }

    test("a delivery is not accepted again with the other signature of ECDSA that follows from the first") {
        val pair = crypto.keys.generate(KeyType.P256)
        val key = VerificationKey.Public(pair.publicKey, MessageSignatureAlgorithm.EcdsaP256Sha256)
        val signature = ecdsa(pair.privateKey, keyId = "ec")
        val twin = signedBy("ec" to twinOf(signature))
        val clock = TestClock(Instant.fromEpochSeconds(CREATED))
        val verifier = verifierOf(clock, "ec" to key)

        verifierOf(clock, "ec" to key).verify(twin, ByteString()) shouldBe Verdict.Accepted
        verifier.verify(signedBy("ec" to signature), ByteString()) shouldBe Verdict.Accepted
        verifier.verify(twin, ByteString()) shouldBe replayed
    }

    test("a delivery is remembered up to and including the last second the policy accepts it") {
        val key = crypto.keys.generateSecret()
        val clock = TestClock(Instant.fromEpochSeconds(CREATED))
        val verifier = verifierOf(clock, "k" to VerificationKey.Shared(key))
        val delivery = signedBy("k" to hmac(key, keyId = "k"))

        verifier.verify(delivery, ByteString()) shouldBe Verdict.Accepted
        clock.advanceBy(90.seconds)
        verifier.verify(delivery, ByteString()) shouldBe replayed
        clock.advanceBy(999.milliseconds)
        verifier.verify(delivery, ByteString()) shouldBe replayed
        clock.advanceBy(1.milliseconds)
        verifier.verify(delivery, ByteString()) shouldBe
            Verdict.Refused("No signature of the delivery verifies under the policy")
    }
})
