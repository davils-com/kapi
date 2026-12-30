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

package com.davils.kapi.mcp.core.plugin

import com.davils.kapi.mcp.core.Contribution

class PluginLoader : ClassLoader(EchoPlugin::class.java.classLoader) {
    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        val isOwn = name.startsWith(EchoPlugin::class.java.name)
        val own = name.takeIf { isOwn }?.let { wanted -> findLoadedClass(wanted) ?: defined(wanted) }
        return own ?: super.loadClass(name, resolve)
    }

    fun contributionOf(namespace: String): Contribution {
        val constructor = loadClass(EchoPlugin::class.java.name).getDeclaredConstructor()
        val made = constructor.newInstance()
        check(made !is EchoPlugin && made is Function1<*, *>) { "The plugin shares its class with the application" }
        val method = made.javaClass.getMethod("invoke", String::class.java)
        return method.invoke(made, namespace) as Contribution
    }

    private fun defined(name: String): Class<*> {
        val file = name.replace(oldChar = '.', newChar = '/') + ".class"
        val bytes = checkNotNull(getResourceAsStream(file)) { "There is no class $name" }.use { it.readBytes() }
        return defineClass(name, bytes, 0, bytes.size)
    }
}
