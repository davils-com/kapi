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

package com.davils.kapi.codegen.core.asyncapi.fixture

import com.davils.kapi.runtime.server.channel.ChannelLimits
import com.davils.kapi.runtime.server.operation.Routes
import java.lang.invoke.MethodHandles
import java.lang.reflect.Proxy

private val limits: Class<ChannelLimits> = ChannelLimits::class.java

internal fun routesOf(type: Class<*>): Routes {
    val constructor = type.constructors.first { candidate -> candidate.parameterTypes.last() == limits }
    val arguments = constructor.parameterTypes.map { parameter ->
        ChannelLimits.Default.takeIf { parameter == limits } ?: idle(parameter)
    }
    val creation = MethodHandles.publicLookup().unreflectConstructor(constructor)
    return creation.invokeWithArguments(arguments) as Routes
}

private fun idle(service: Class<*>): Any =
    Proxy.newProxyInstance(service.classLoader, arrayOf(service)) { _, _, _ -> null }
