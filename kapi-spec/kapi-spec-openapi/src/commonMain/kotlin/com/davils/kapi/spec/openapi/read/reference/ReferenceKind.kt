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

package com.davils.kapi.spec.openapi.read.reference

import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.openapi.read.shape.Keys
import kotlin.reflect.KClass
import com.davils.kapi.spec.openapi.model.content.Example as ExampleModel
import com.davils.kapi.spec.openapi.model.content.Link as LinkModel
import com.davils.kapi.spec.openapi.model.content.MediaType as MediaTypeModel
import com.davils.kapi.spec.openapi.model.content.RequestBody as RequestBodyModel
import com.davils.kapi.spec.openapi.model.content.Response as ResponseModel
import com.davils.kapi.spec.openapi.model.parameter.Header as HeaderModel
import com.davils.kapi.spec.openapi.model.parameter.Parameter as ParameterModel
import com.davils.kapi.spec.openapi.model.path.Callback as CallbackModel
import com.davils.kapi.spec.openapi.model.path.PathItem as PathItemModel
import com.davils.kapi.spec.openapi.model.schema.Schema as SchemaModel
import com.davils.kapi.spec.openapi.model.security.SecurityScheme as SecuritySchemeModel

internal enum class ReferenceKind(val label: String, val type: KClass<out Element>, val section: String) {
    Schema("a schema", SchemaModel::class, Keys.SCHEMAS),
    Response("a response", ResponseModel::class, Keys.RESPONSES),
    Parameter("a parameter", ParameterModel::class, Keys.PARAMETERS),
    Example("an example", ExampleModel::class, Keys.EXAMPLES),
    RequestBody("a request body", RequestBodyModel::class, Keys.REQUEST_BODIES),
    Header("a header", HeaderModel::class, Keys.HEADERS),
    SecurityScheme("a security scheme", SecuritySchemeModel::class, Keys.SECURITY_SCHEMES),
    Link("a link", LinkModel::class, Keys.LINKS),
    Callback("a callback", CallbackModel::class, Keys.CALLBACKS),
    PathItem("a path item", PathItemModel::class, Keys.PATH_ITEMS),
    MediaType("a media type", MediaTypeModel::class, Keys.MEDIA_TYPES),
}
