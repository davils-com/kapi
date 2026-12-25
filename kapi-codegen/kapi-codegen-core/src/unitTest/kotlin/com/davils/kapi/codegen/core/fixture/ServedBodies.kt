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

package com.davils.kapi.codegen.core.fixture

import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kapi.runtime.server.request.Request
import io.kotest.matchers.types.shouldBeInstanceOf

private const val NO_CONTENT: Int = 204

internal class ServedBodies(private val routes: Routes, private val services: GeneratedServices) {
    val received: List<List<Any?>> get() = services.received

    fun at(operation: String, mediaType: MediaType = MediaType.Json): ServedBody =
        ServedBody(routes.operations.first { candidate -> candidate.name == operation }, mediaType)

    suspend fun takes(operation: String, query: String): Boolean {
        val served = routes.operations.first { candidate -> candidate.name == operation }
        val request = Request.of(operation = served.name, method = served.method, path = served.path) {
            rawQuery = query
        }
        return served.handler(request).status == NO_CONTENT
    }

    companion object {
        suspend fun <T> of(
            generation: Generation,
            group: String = "PetstoreDefault",
            kind: String = "Service",
            block: suspend (ServedBodies) -> T,
        ): T {
            val generated = generation.shouldBeInstanceOf<Generation.Generated>()
            return KotlinCompilation.loaded(generated.files) { loader ->
                val services = GeneratedServices(loader)
                block(ServedBodies(services.routes(group = group, kind = kind), services))
            }
        }
    }
}
