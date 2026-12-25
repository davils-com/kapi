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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kapi.spec.openapi.read.shape.FieldKind
import com.davils.kapi.spec.openapi.read.shape.Keys

internal object SwaggerShapes {
    private val formatted: Map<String, FieldKind> = mapOf(SwaggerKeys.COLLECTION_FORMAT to FieldKind.Text)

    private val declared: Set<String> = setOf(Keys.IN, Keys.NAME, Keys.DESCRIPTION, Keys.REQUIRED)

    private val written: Set<String> = setOf(Keys.SCHEMA, Keys.CONTENT, Keys.STYLE, Keys.EXPLODE)

    val document: SwaggerShape = SwaggerShape(
        subject = "The document",
        kinds = mapOf(SwaggerKeys.HOST to FieldKind.Text, SwaggerKeys.BASE_PATH to FieldKind.Text),
        lists = setOf(SwaggerKeys.SCHEMES, SwaggerKeys.CONSUMES, SwaggerKeys.PRODUCES),
        foreign = setOf(Keys.OPENAPI, Keys.SERVERS, Keys.COMPONENTS),
    )

    val operation: SwaggerShape = SwaggerShape(
        subject = "An operation",
        lists = setOf(SwaggerKeys.SCHEMES, SwaggerKeys.CONSUMES, SwaggerKeys.PRODUCES),
        foreign = setOf(Keys.REQUEST_BODY, Keys.SERVERS),
    )

    val body: SwaggerShape = SwaggerShape(
        subject = "A body parameter",
        kinds = mapOf(Keys.REQUIRED to FieldKind.Flag),
        known = declared + Keys.SCHEMA,
    )

    val form: SwaggerShape = SwaggerShape(
        subject = "A form field",
        kinds = formatted + mapOf(Keys.REQUIRED to FieldKind.Flag, Keys.NAME to FieldKind.Text),
        known = declared + SimpleSchemaUpgrade.keys + SwaggerKeys.COLLECTION_FORMAT + Keys.ALLOW_EMPTY_VALUE,
    )

    val parameter: SwaggerShape = SwaggerShape(
        subject = "A parameter",
        kinds = formatted,
        foreign = written,
    )

    val contentType: SwaggerShape = SwaggerShape(
        subject = "A parameter",
        kinds = formatted,
        lists = setOf(Keys.ENUM),
        foreign = written,
    )

    val header: SwaggerShape = SwaggerShape(
        subject = "A header",
        kinds = formatted,
        foreign = written,
    )

    val response: SwaggerShape = SwaggerShape(
        subject = "A response",
        kinds = mapOf(Keys.EXAMPLES to FieldKind.Mapping),
        foreign = setOf(Keys.CONTENT),
    )

    val schema: SwaggerShape = SwaggerShape(
        subject = "A schema",
        kinds = formatted + mapOf(SwaggerKeys.NULLABLE to FieldKind.Flag),
    )

    val basic: SwaggerShape = SwaggerShape(
        subject = "A security scheme of type basic",
        known = setOf(Keys.TYPE, Keys.DESCRIPTION),
    )

    val oauth: SwaggerShape = SwaggerShape(
        subject = "A security scheme of type oauth2",
        known = setOf(
            Keys.TYPE,
            Keys.DESCRIPTION,
            SwaggerKeys.FLOW,
            Keys.AUTHORIZATION_URL,
            Keys.TOKEN_URL,
            Keys.SCOPES,
        ),
    )

    val placed: Map<String, SwaggerShape> = mapOf(SwaggerKeys.BODY to body, SwaggerKeys.FORM_DATA to form)

    val schemes: Map<String, SwaggerShape> = mapOf(SwaggerKeys.BASIC to basic, SwaggerKeys.OAUTH2 to oauth)
}
