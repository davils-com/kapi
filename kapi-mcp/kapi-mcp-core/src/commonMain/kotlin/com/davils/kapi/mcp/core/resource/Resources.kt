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

package com.davils.kapi.mcp.core.resource

/**
 * Declares a resource on its own, to put it into a contribution later.
 *
 * @param uri the URI.
 * @param name the name for programs.
 * @param block declares the resource.
 * @return the resource.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration is not valid.
 * @since 2.3.0
 */
public fun resource(uri: String, name: String, block: ResourceBuilder.() -> Unit): Resource {
    val builder = ResourceBuilder(uri, name)
    builder.block()
    return builder.build()
}

/**
 * Declares a template of resources on its own, to put it into a contribution later.
 *
 * @param uriTemplate the template of the URIs.
 * @param name the name for programs.
 * @param block declares the template.
 * @return the template.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration is not valid.
 * @since 2.3.0
 */
public fun resourceTemplate(uriTemplate: String, name: String, block: TemplateBuilder.() -> Unit): ResourceTemplate {
    val builder = TemplateBuilder(uriTemplate, name)
    builder.block()
    return builder.build()
}
