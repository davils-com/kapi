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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kapi.runtime.client.oauth.ClientAuthentication
import com.davils.kapi.runtime.client.oauth.OAuthSettingsBuilder
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val ISSUER: String = "https://id.example.com"

private const val LONG: Int = 200

private fun nameOf(client: String, issuer: String): String {
    val builder = OAuthSettingsBuilder(isFollowingRedirects = false)
    builder.issuer = issuer
    builder.clientId = client
    builder.authentication = ClientAuthentication.SecretBasic(Secret("s"))
    return MetadataName.of(builder.build())
}

class MetadataNameTest : FunSpec({
    context("the name of the metadata cache") {
        test("tells clients and issuers apart, whatever characters they hold") {
            nameOf(client = "0oA_Shop", issuer = "https://login.example.com/tenant") shouldBe
                "kapi-oauth-metadata.client-0oa-shop.at-login-example-com-tenant"
            nameOf(client = "mail", issuer = ISSUER) shouldBe
                "kapi-oauth-metadata.client-mail.at-id-example-com"
        }

        test("is the plain one when no valid name can be made") {
            nameOf(client = "x".repeat(LONG), issuer = ISSUER) shouldBe "kapi-oauth-metadata"
            nameOf(client = "ü", issuer = ISSUER) shouldBe "kapi-oauth-metadata"
        }
    }
})
