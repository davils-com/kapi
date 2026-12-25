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

import com.davils.kapi.runtime.server.operation.Routes
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Proxy
import java.lang.reflect.WildcardType

private const val ROOT: String = "com.example.petstore."

private const val NO_CONTENT: String = "\$NoContent"

private val packages: Map<String, String> = mapOf("Service" to "server.", "Receiver" to "webhook.")

internal class GeneratedServices(private val loader: ClassLoader) : InvocationHandler {
    private val passed: MutableList<List<Any?>> = mutableListOf()

    val received: List<List<Any?>> get() = passed.toList()

    fun routes(group: String, kind: String): Routes {
        val packageName = ROOT + packages.getValue(kind)
        val service = loader.loadClass(packageName + group + kind)
        val proxy = Proxy.newProxyInstance(loader, arrayOf(service), this)
        val routes = loader.loadClass(packageName + group + "Routes").getConstructor(service)
        return routes.newInstance(proxy) as Routes
    }

    override fun invoke(proxy: Any, method: Method, arguments: Array<out Any?>?): Any? {
        passed += arguments.orEmpty().dropLast(1)
        val continuation = method.genericParameterTypes.last() as ParameterizedType
        val result = continuation.actualTypeArguments.single() as WildcardType
        val response = result.lowerBounds.single() as Class<*>
        val answer = loader.loadClass(response.name + NO_CONTENT)
        return answer.getField("INSTANCE").get(null)
    }
}
