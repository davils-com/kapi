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

import org.gradle.api.attributes.java.TargetJvmEnvironment
import org.gradle.api.attributes.plugin.GradlePluginApiVersion
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetAttribute

plugins {
    id("kapi.gradle-plugin")
}

kreate {
    project {
        description = "The Gradle plugin of kapi, the API toolkit of Davils: generates Kotlin from OpenAPI and " +
            "AsyncAPI documents in an isolated worker, wires the sources and runtimes into JVM and multiplatform " +
            "projects, lints the documents and reports every diagnostic as JSON and SARIF."

        coverage {
            instrumentation {
                includedClasses.add("com.davils.kapi.codegen.gradle.*")
            }
        }
    }
}

gradlePlugin {
    website = "https://github.com/davils-com/kapi"
    vcsUrl = "https://github.com/davils-com/kapi"
    plugins {
        register("kapi") {
            id = "com.davils.kapi"
            displayName = "kapi"
            description = "Generates typed Kotlin clients, servers and models on Ktor from OpenAPI and AsyncAPI."
            implementationClass = "com.davils.kapi.codegen.gradle.CodegenPlugin"
            tags = listOf("openapi", "asyncapi", "codegen", "ktor", "kotlin", "multiplatform", "davils")
        }
    }
}

dependencies {
    compileOnly(project(":kapi-codegen:kapi-codegen-core"))
    compileOnly(libs.kotlin.gradle.plugin)
    constraints {
        implementation(libs.jetbrains.annotations)
    }
}

configurations.matching { configuration -> configuration.name == "unitTestImplementation" }.configureEach {
    dependencies.add(project.dependencies.gradleApi())
    dependencies.add(project.dependencies.gradleTestKit())
    dependencies.add(project.dependencies.create(libs.kotlin.gradle.plugin.get()))
    dependencies.add(project.dependencies.project(":kapi-codegen:kapi-codegen-core"))
}

val generator: String = ":kapi-codegen:kapi-codegen-core"
val client: String = ":kapi-runtime:kapi-runtime-client"
val server: String = ":kapi-runtime:kapi-runtime-server"
val operation: String = ":kapi-mcp:kapi-mcp-operation"

fun classpathOf(
    name: String,
    notations: List<Any>,
    configure: AttributeContainer.() -> Unit,
): NamedDomainObjectProvider<ResolvableConfiguration> {
    val scope = configurations.dependencyScope("${name}Dependencies") {
        notations.forEach { notation -> dependencies.add(project.dependencies.create(notation)) }
    }
    return configurations.resolvable(name) {
        extendsFrom(scope.get())
        attributes {
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
            configure()
        }
    }
}

fun AttributeContainer.jvm() {
    attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
    attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named("standard-jvm"))
    attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
    attribute(GradlePluginApiVersion.GRADLE_PLUGIN_API_VERSION_ATTRIBUTE, objects.named(gradle.gradleVersion))
}

fun AttributeContainer.wasm() {
    attribute(Usage.USAGE_ATTRIBUTE, objects.named("kotlin-runtime"))
    attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named("non-jvm"))
    attribute(KotlinPlatformType.attribute, KotlinPlatformType.wasm)
    attribute(KotlinWasmTargetAttribute.wasmTargetAttribute, KotlinWasmTargetAttribute.js)
}

fun AttributeContainer.native(target: String) {
    attribute(Usage.USAGE_ATTRIBUTE, objects.named("kotlin-api"))
    attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named("non-jvm"))
    attribute(KotlinPlatformType.attribute, KotlinPlatformType.native)
    attribute(KotlinNativeTarget.konanTargetAttribute, target)
}

val serverRuntimes: List<Any> = listOf(project(client), project(server), project(operation))
val pluginsUnderTest = classpathOf(
    name = "functionalTestPlugins",
    notations = listOf(libs.kotlin.gradle.plugin.get(), libs.kotlin.serialization.gradle.plugin.get()),
) { jvm() }
val generatorUnderTest = classpathOf(name = "functionalTestGenerator", notations = listOf(project(generator))) { jvm() }
val jvmRuntimes = classpathOf(name = "functionalTestJvm", notations = serverRuntimes) { jvm() }
val wasmRuntimes = classpathOf(name = "functionalTestWasm", notations = listOf(project(client), project(operation))) { wasm() }
val linuxRuntimes = classpathOf(name = "functionalTestLinuxX64", notations = serverRuntimes) { native("linux_x64") }
val macosRuntimes = classpathOf(name = "functionalTestMacosArm64", notations = serverRuntimes) { native("macos_arm64") }

val classpathsUnderTest: Map<String, FileCollection> = mapOf(
    "kapi.test.plugin" to files(sourceSets.main.map { main -> main.runtimeClasspath }, pluginsUnderTest),
    "kapi.test.generator" to files(generatorUnderTest),
    "kapi.test.jvm" to files(jvmRuntimes),
    "kapi.test.wasm" to files(wasmRuntimes),
    "kapi.test.linuxX64" to files(linuxRuntimes),
    "kapi.test.macosArm64" to files(macosRuntimes),
)

val writeClasspathsUnderTest = tasks.register<WriteProperties>("writeClasspathsUnderTest") {
    destinationFile = layout.buildDirectory.file("kapi-test/classpaths.properties")
    classpathsUnderTest.forEach { (name, classpath) ->
        val path = classpath.elements.map { elements ->
            elements.joinToString(File.pathSeparator) { element -> element.asFile.path }
        }
        property(name, path)
    }
}

tasks.withType<Test>().matching { task -> task.name == "unitTest" }.configureEach {
    val classpathsFile = writeClasspathsUnderTest.flatMap { task -> task.destinationFile }
    dependsOn(writeClasspathsUnderTest)
    classpathsUnderTest.forEach { (name, classpath) ->
        inputs.files(classpath).withPropertyName(name).withNormalizer(ClasspathNormalizer::class)
    }
    jvmArgumentProviders.add(
        CommandLineArgumentProvider { listOf("-Dkapi.test.classpaths=${classpathsFile.get().asFile.path}") },
    )
    maxHeapSize = "3g"
}
