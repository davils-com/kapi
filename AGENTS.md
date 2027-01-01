# AGENTS.md

Binding rules for every agent and every person working in this repository. kapi is the API toolkit of Davils: it reads
OpenAPI and AsyncAPI documents strictly, checks them with located diagnostics, validates JSON Schema 2020-12, and
generates typed Kotlin clients, servers, models, mocks, webhooks and WebSocket channels on top of Ktor. The client
runtime runs on the JVM, on WebAssembly (`wasmJs`) and on Kotlin/Native (`linuxX64`, `macosArm64`, `mingwX64`); the
server runtime runs on the JVM and on Kotlin/Native; the generator and the Gradle plugin run on the JVM. kapi reports
through events on [konfetti](https://github.com/davils-com/konfetti) topics, meters and spans in
[kollect](https://github.com/davils-com/kollect) and log records through the `Logger` of `kore-kheck`, parses YAML and
JSON with [kaml](https://github.com/davils-com/kaml), uses [krypt](https://github.com/davils-com/krypt) for digests,
JOSE and mutual TLS, [kompress](https://github.com/davils-com/kompress) for content codings and
[kontinuity](https://github.com/davils-com/kontinuity) for resilience, and is built on
[Kore](https://github.com/davils-com/kore). It is published under the Apache License 2.0 and is built for enterprise and
critical infrastructure, with security and correctness first.

## Repository

| Module | Artifact | Purpose |
|---|---|---|
| `kapi-spec/kapi-spec-core` | `com.davils:kapi-spec-core` | What every API document shares: sources, loading through kaml within limits, `$ref` resolution with confinement, resolvers, located diagnostics, the severity policy, overlays, writing, maps keyed by input in balanced trees and the comparison of two versions of a document |
| `kapi-spec/kapi-spec-schema` | `com.davils:kapi-spec-schema` | JSON Schema 2020-12 with the dialects of OpenAPI 3.0 and 3.1: a bounded validator over YAML nodes and JSON elements and format assertions, matching patterns with the linear matcher of `kapi-runtime-core` |
| `kapi-spec/kapi-spec-openapi` | `com.davils:kapi-spec-openapi` | OpenAPI 3.0, 3.1 and 3.2: the model, the strict reader, the upgrade of Swagger 2.0, the rules, the structure check against the official schemas and the comparison of two versions |
| `kapi-spec/kapi-spec-asyncapi` | `com.davils:kapi-spec-asyncapi` | AsyncAPI 3: the model, the strict reader, the rules, the structure check against the official schema and the comparison of two versions, with the WebSocket binding |
| `kapi-spec/kapi-spec-testing` | `com.davils:kapi-spec-testing` | Test support for readers of documents: a corpus of OpenAPI documents, hostile documents and an in-memory resolver |
| `kapi-runtime/kapi-runtime-core` | `com.davils:kapi-runtime-core` | What generated code runs on: codecs, the content codings `gzip`, `deflate` and `br` on kompress, wire types, parameter styles, headers, content negotiation, credentials, validation with a linear pattern matcher, problem details, HTTP semantics and the destination policy |
| `kapi-runtime/kapi-runtime-client` | `com.davils:kapi-runtime-client` | Calls over the Ktor `HttpClient` of the application: credentials and OAuth 2, streams, server-sent events, pages, resilience, telemetry and WebSocket sessions |
| `kapi-runtime/kapi-runtime-xml` | `com.davils:kapi-runtime-xml` | The XML codec on kxml: `application/xml`, `text/xml` and every `+xml` type, read strictly within limits and without document type declarations or external entities |
| `kapi-runtime/kapi-runtime-yaml` | `com.davils:kapi-runtime-yaml` | The YAML codec on kaml: `application/yaml`, `application/x-yaml` and every `+yaml` type, within limits of aliases, depth and size and mapped through the JSON data model |
| `kapi-runtime/kapi-runtime-server` | `com.davils:kapi-runtime-server` | The Ktor server plugin, for the JVM and Kotlin/Native: requests read and checked as a whole, negotiation, streaming, authorization, problems and WebSocket channels |
| `kapi-runtime/kapi-runtime-server-ipc` | `com.davils:kapi-runtime-server-ipc` | The bridge to `konnect-ipc-server`, for the JVM and Kotlin/Native: the plugin `IpcPeers` hands the process on the other side of a local connection to the server as `PeerAttributes.identity` |
| `kapi-runtime/kapi-runtime-server-tls` | `com.davils:kapi-runtime-server-tls` | The bridge to `krypt-tls`, for the JVM only: the plugin `TlsPeers` hands the client certificate chain krypt verified for a mutual TLS connection to the server as `PeerAttributes.certificates` |
| `kapi-runtime/kapi-runtime-testing` | `com.davils:kapi-runtime-testing` | Test support for generated code: fake credentials, mock engines and contract assertions |
| `kapi-codegen/kapi-codegen-core` | `com.davils:kapi-codegen-core` | The generator, for the JVM only: audits a document, names what it declares and emits Kotlin with KotlinPoet, with the provenance of every file |
| `kapi-codegen/kapi-codegen-gradle` | `com.davils:kapi-codegen-gradle` | The Gradle plugin `com.davils.kapi`: specifications, generation in an isolated worker, lint, compatibility checks and reports |
| `kapi-mcp/kapi-mcp-core` | `com.davils:kapi-mcp-core` | What applications and plugins contribute to the Model Context Protocol, without a transport: tools, resources, prompts and servers in a `Contribution`, and the `Catalog` that takes them at run time, checks arguments and results, asks for approvals, runs interceptors, audits and drains. It depends on nothing but Kore, konfetti, kollect, coroutines, kotlinx.serialization and kotlinx-io, so plugins with class loaders of their own share it |
| `kapi-mcp/kapi-mcp-operation` | `com.davils:kapi-mcp-operation` | Tools and resources made of the operations of an OpenAPI document: `OperationTools`, which generated code describes, how the arguments of a model become a `Call` and an `Exchange` becomes a result, and `jsonSchemas`, the `SchemaCompiler` on `kapi-spec-schema` |
| `kapi-mcp/kapi-mcp-protocol/kapi-mcp-protocol-core` | `com.davils:kapi-mcp-protocol-core` | The Model Context Protocol as kapi writes and reads it: `Message`, the strict `MessageReader`, the parameters of the methods, the JSON of definitions and replies, headers, versions and error codes. The core of the official SDK is behind it. Everything is `@DavilsInternal` |
| `kapi-mcp/kapi-mcp-protocol/kapi-mcp-protocol-server` | `com.davils:kapi-mcp-protocol-server` | The only module that touches the server SDK: a `Conversation` runs one session of the SDK over a transport of kapi and hands every request to a `Service`. Everything is `@DavilsInternal` |
| `kapi-mcp/kapi-mcp-server` | `com.davils:kapi-mcp-server` | `endpoint`, the `Routes` that offer a `Catalog` over HTTP in every version of the protocol, with sessions, origins and the metadata of RFC 9728; `lineServer` for standard input and output; `localCaller`, which runs operations of an `ApiServer` as tools inside the process, without Ktor on that of `apiServer`. No type of the SDK shows in it |
| `kapi-mcp/kapi-mcp-protocol/kapi-mcp-protocol-client` | `com.davils:kapi-mcp-protocol-client` | The only module that touches the client SDK: it asks one question, or holds the session of a handshake, over a carrier of kapi and hands every answer back as JSON. Everything is `@DavilsInternal` |
| `kapi-mcp/kapi-mcp-client` | `com.davils:kapi-mcp-client` | `connection` to a foreign server over HTTP, on the `ApiClient`, or over a `ServerLine` of the application: lists, calls, resources and prompts in every version of the protocol, the login with OAuth 2.0, the pins that hold a server to what was approved, `Connection.contribution`, which offers it in a `Catalog`, and `listen` and `contributions`, which follow what it says by itself. No type of the SDK shows in it |
| `kapi-mcp/kapi-mcp-client-process` | `com.davils:kapi-mcp-client-process` | `connection(launcher, scope, server)` and `processLine`, the `ServerLine` to a server that is a program on this machine, on `knot-process`: its command and variables, its messages line by line, its standard error for a `ProgramLog`, how often it may be started, and its end with everything it started |
| `kapi-mcp/kapi-mcp-testing` | `com.davils:kapi-mcp-testing` | Test support for tools: `RecordingApprovals`, `RecordingAudit`, `fakeServer`, the `ServerLine` of a server that says what a test wants, and, on the JVM and Kotlin/Native, `Endpoint.connected`, which serves an endpoint in the test host of Ktor and calls it through a `Connection` |
| `kapi-bom` | `com.davils:kapi-bom` | The bill of materials of every module and of the `-jvm` artifact of the multiplatform ones for Maven; `kapiBomCheck` compares the POM with the modules |
| `build-logic` | - | One convention plugin per concern, composed by `kapi.kotlin-library` for a library module on every target, `kapi.server-library` for a module on the JVM and Kotlin/Native without WebAssembly, `kapi.jvm-library` for a module only the JVM offers, `kapi.gradle-plugin` for the Gradle plugin, `kapi.bom` for the BOM and `kapi.root` for the root project; they hold nothing but `plugins { }` and `kreate { }` |

The code is ported from the OpenAPI stack of an internal Davils project and hardened and extended on the way.

The modules are grouped by role: `kapi-spec` reads and checks documents, `kapi-runtime` is what applications and
generated code depend on, `kapi-codegen` turns documents into Kotlin, and `kapi-mcp` offers and calls tools over the
Model Context Protocol. Every module carries the name of its group, and its Gradle path is `:<group>:<module>`, such as
`:kapi-runtime:kapi-runtime-client`. `kapi-mcp-protocol` is a group inside `kapi-mcp` that publishes nothing itself:
`:kapi-mcp:kapi-mcp-protocol:kapi-mcp-protocol-core` and its neighbours are its modules. Types carry no prefix of the
specification they belong to: the package says where they come from, such as
`com.davils.kapi.spec.openapi.model.path.Operation`.
Each specification has exactly one entry point, such as `OpenApi`, `AsyncApi` and `JsonSchema`.

The package of a module is `com.davils.kapi.<module>` with every dash a dot, such as `com.davils.kapi.runtime.client`,
and its Java module has the same name. It is declared in `src/jvmMain/java/module-info.java` of a multiplatform module
and in `src/main/java/module-info.java` of a JVM module, which exports only packages with public API, never an
`internal` package.

## Targets

Every module of `kapi-spec` and `kapi-runtime-core`, `kapi-runtime-client`, `kapi-runtime-xml`, `kapi-runtime-yaml`,
`kapi-runtime-testing`, `kapi-mcp-core`, `kapi-mcp-operation`, `kapi-mcp-protocol-core`, `kapi-mcp-protocol-client`,
`kapi-mcp-client` and `kapi-mcp-testing` are Kotlin Multiplatform with the targets `jvm`, `wasmJs`, `linuxX64`,
`macosArm64` and `mingwX64`.
`kapi-runtime-server`, `kapi-runtime-server-ipc`, `kapi-mcp-protocol-server` and `kapi-mcp-server` are Kotlin
Multiplatform with `jvm` and the three native targets but without WebAssembly, because Ktor serves no WebAssembly; a
native server runs on the CIO engine of Ktor. `kapi-mcp-client-process` has the same targets, because `knot-process`
has them and WebAssembly starts no programs. `kapi-runtime-server-tls` and the modules of `kapi-codegen` are for the
JVM only, because `krypt-tls` and the generator are. The Wasm tests run under Node.js; the native tests run on the host
they are built for, so a macOS host runs those of `macosArm64` and compiles those of the other native targets.

- Code lives in `src/commonMain/kotlin`. Code that the JVM and Kotlin/Native share but WebAssembly lacks lives in
  `src/jvmAndNativeMain/kotlin`, such as the server parts of `kapi-runtime-testing` and `kapi-mcp-testing`. What differs per platform hides
  behind an `internal expect fun` in `<Role>.kt` with its `actual` in `<Role>.jvm.kt`, `<Role>.wasmJs.kt` and
  `<Role>.native.kt`, and a test proves what each target does. kapi declares no `expect` or `actual` class: they are a
  Beta language feature.
- Content codings run on kompress on every target: `ContentCoding`, `decoded`, `encoded` and the Ktor
  `CodingEncoder` of `kapi-runtime-core` code and decode `gzip`, `deflate` (zlib) and `br` within the limits of the
  client and the server. No `java.util.zip` and no other platform codec is used in main code.
- Generated code uses no API of the JVM: models, clients, senders and tools compile on every target, servers, mocks and
  receivers on the JVM and Kotlin/Native.
- I/O is `suspend`. kapi never chooses a dispatcher and never starts a thread or a timer of its own; it runs in the
  scope of the caller or of Ktor.

## Verify

```bash
./gradlew check
```

Nothing is done until it is green. `check` compiles with warnings as errors (Kotlin with progressive mode and extra
warnings, javac with `-Xlint:all -Werror`), runs Detekt with type resolution, the Kreate rule set and `allRules` over
the main and the test sources, the tests on the JVM, on Wasm and on the native target of the host, Kover verification
at 97 % of lines, branches and instructions, the API and semver check, the license header check, the changelog check,
every Trivy scan, the standards audit and the Kreate assurance gate, which blocks on every finding. The gate reads
OSV.dev and deps.dev and Trivy downloads its database, so `check` needs the network. The build runs on JDK 25; Java
toolchains are never downloaded, and the Kotlin/Native toolchain comes through the native toolchain repository of
Kreate. The native tests link `krypt-primitive`, which needs `libcrypto` of OpenSSL 3 on the host, such as
`openssl@3` of Homebrew on macOS.

## Code rules

Enforced by Detekt with the Kreate rule set, the `libraries` rule set, `allRules` and warnings as errors, without a
baseline, for main and test sources alike. Build scripts and `build-logic` follow the same rules.

- **License header first.** Every `.kt`, `.kts`, `.java`, `.properties` and YAML file starts with the Apache 2.0
  header, byte for byte as in the existing files.
- **No comments.** No `//`, no `/* */` other than the license header. Names, types and tests carry the intent.
- **KDoc on public API only**, with `@param`, `@return`, `@throws` and `@since`. A new declaration gets the version it
  first ships in; existing `@since` values never change. KDoc states behaviour on invalid input, the limits that apply,
  thread safety and every security consideration.
- **No `else`.** Return early; a `when` over a sealed type or an enum is exhaustive without `else ->`. At most two
  `return` statements per function.
- **At most two chained calls.** Name intermediate results and computed conditions.
- **Named arguments** for every call with more than three arguments or with several arguments of one type.
- **One top-level type per file**, named after it; a file of functions is named after its role.
- **No package for a single file**, except the root package and `internal` packages.
- **No `!!`, no `lateinit`.**
- **Explicit API.** Everything is `internal` unless a consumer needs it. What another kapi module or generated code
  needs but a consumer does not is public and annotated with Kore's `@DavilsInternal`.
- **Names.** No type, file, function or property carries the name of the library as a prefix: `Document`, never
  `KapiDocument`. The ids of the Gradle plugins keep their `kapi.` prefix, the published plugin is `com.davils.kapi`,
  and the extension keywords of documents are `x-kapi-*`.
- **Immutable values.** Public types are immutable. No public `data class`: a public value writes `equals`,
  `hashCode` and `toString` by hand and is listed in the `UseDataClass` excludes of `detekt.yaml`; `value class` stays
  allowed.
- **Kotlin first.** Suspending calls are the primary API, configuration is a DSL of `ValidatingBuilder`s, and typed
  results are `Outcome`s of Kore or sealed results with sealed failures. Atomics come from `kotlin.concurrent.atomics`
  through a local `@OptIn(ExperimentalAtomicApi::class)`; experimental API never appears in a public signature.
- **Nothing global.** No mutable singletons, no static configuration, no global registry, no global caches, no
  threads or timers of the library's own.
- **No warning of IntelliJ either.** Fix the cause or configure Detekt, with a reason, where IntelliJ and Detekt
  disagree; never `@Suppress` or `noinspection`, except `#noinspection UnusedVersionCatalogEntry` on catalog entries
  that only `build-logic` reads. One exception is accepted as it is: the weak warning HttpUrlsUsage on deliberate
  `http://` URLs, such as the ids of the JSON Schema meta-schemas, cases of the JSON Schema test suite, examples of RFCs
  and the URLs that tests prove are refused; they stay unchanged and unsuppressed.
- **Logging through kore-kheck only.** The client, its OAuth source and the server log to the `Logger` of `kore-kheck`
  set as `logger` in their settings, which defaults to `Logger.None`. The specification modules, the codecs and the
  generator never log.
  - `kore-kheck` is the one logging dependency of kapi, an `api` dependency of `kapi-runtime-core`. kapi never depends
    on `kheck-core` or `kheck-testing`, not even in tests. Tests use a recording logger fixture of their module.
  - `LogWriter` of `kapi-runtime-core` is the only caller of a logger. It makes its child, `client`, `oauth` or
    `server`, once per instance and goes through the inline `log` of `kore-kheck` inside `isolated`, so a disabled
    level builds no record and a logger that throws never changes a call or a reply. The default resilience and
    protection of the client hand the child `resilience` to kontinuity, which logs the transitions of the breaker.
  - Nothing is logged per call or request that succeeds; only refusals and failures are: a retried attempt, a call
    the protection refuses, a stream that ends before its last event, a failed discovery of OAuth metadata, and on the
    server a request its admission refuses (`x-kapi-criticality`), one a rate limit refuses, one refused because the
    server is full, one whose caller it cannot authorize, one that is not what the document declares and a handler
    that fails unexpectedly. Every one of them can repeat, so it is written at its first, second, fourth and every
    further power-of-two occurrence through `Occurrences`, with the count as `kapi.occurrences`.
  - Messages are constant sentences and never interpolated. Field keys start with `kapi.`, except the keys of
    OpenTelemetry such as `error.type` and `http.response.status_code`. A record never shows a body, a credential, a
    token, a parameter value, the message of a failure or a header such as `Authorization`, `Cookie` or a signature;
    a failure appears only by the name of its type.
  - A new record gets a test of its level, its logger and its fields.

## Document rules

- **No network and no file system in the library.** Documents are read through suspending resolvers the caller
  implements. A remote reference is refused unless the caller configures a resolver for it; the file resolver lives in
  the JVM generator of `kapi-codegen-core` and stays confined to its root.
- **Every finding is located.** A diagnostic names its code, its severity, the source, the JSON Pointer and the line
  and column, and shows untrusted text through `SafeText`. Codes are stable API.
- **Nothing is guessed.** What a document leaves open, kapi reports instead of assuming; what the generator cannot
  express faithfully, it refuses with a diagnostic instead of emitting something weaker.

## Generator rules

- **Generated code is deterministic**: the same document, options and generator version yield the same bytes on every
  machine, with the provenance of every file.
- **Generated code is safe**: every name from a document becomes a valid Kotlin identifier or is refused, every text is
  escaped for its sink (KDoc, string literal, template), and no document can inject code.
- **Generated code keeps the rules** of this file: explicit API, no `else`, no `!!`, no `lateinit`, no comments other
  than KDoc, and one top-level type per file. Golden tests compile it and check it.
- **A tool is refused rather than weakened.** What a tool of the Model Context Protocol cannot send or answer
  faithfully is an error for an operation marked with `x-kapi-mcp` and a warning for one the options select. The planner
  of tools reads the document itself and never the Kotlin of the models, so `Tools` needs no other artifact.
- **The runtime is the contract.** Generated code only calls public API of the runtime modules, so a runtime fix
  reaches every generated client and server without regeneration.

## Rules for the Model Context Protocol

- **The official SDK stays behind the protocol modules.** Only the modules under `kapi-mcp-protocol` import
  `io.modelcontextprotocol`, and none of its types appears in an `api/*.api`. `-server` and `-client` have no
  `module-info.java`, because the jars of the SDK name no module; `-core` has one. The version is pinned exactly; an
  update runs every test of `kapi-mcp` again.
- **The catalog decides, the transport carries.** Who sees a tool, whether arguments are valid, who approves and what is
  recorded is settled in `Catalog`. An endpoint adds nothing to it and works around nothing in it.
- **A foreign server is not believed.** Its answers are read within limits, its definitions are held to what was
  approved, its hints count only if the application trusts it, and nothing it says chooses a destination, a scope or a
  client without a check. `Connection` never sends a credential to a host it was not meant for.
- **Only the application answers a foreign server.** Without a handler a connection declares no ability and answers no
  question. A handler that fails, is too slow or says nothing never counts as an agreement.
- **Both sides are tested against the SDK.** `ForeignClientTest` and `ForeignServerTest` talk to the client and the
  server of the SDK in every version, `OwnServerTest` to a server of kapi. A change of the protocol keeps them green.
- **Both sides pass the conformance suite of the protocol.** `ConformanceTest` runs `@modelcontextprotocol/conformance`
  against a server and a client of kapi in the versions 2025-11-25 and 2026-07-28. It is skipped unless
  `KAPI_MCP_CONFORMANCE` names the suite, because a build loads nothing from npm. Run it after every change of the
  protocol and before a release, with the version of the suite named here (0.2.0):

  ```bash
  npm install --prefix /tmp/conformance --ignore-scripts @modelcontextprotocol/conformance@0.2.0
  KAPI_MCP_CONFORMANCE=/tmp/conformance/node_modules/@modelcontextprotocol/conformance/dist/index.js ./gradlew :kapi-mcp:kapi-mcp-client:jvmUnitTest --rerun
  ```
- **A failure keeps to itself what happened.** A client learns that a tool failed, never the message of the exception.
- **The logger of the SDK is silent**, because it writes messages and session ids. `SdkLogging` mutes its names only.

## Security rules

Every input of kapi may come from an attacker: documents and overlays, request and response bodies, headers,
parameters, cookies, tokens, server-sent events and WebSocket frames.

- **Limits before work.** Every reader and decoder has limits with hard ceilings: document size, depth, nodes,
  aliases, references, schema evaluation, pattern size, body size, line size, frame size and the number of parts,
  fields and headers. Nothing is truncated silently.
- **No input decides the complexity.** Grammars are hand-written parsers, never regular expressions of the platform.
  Patterns of JSON Schema run in kapi's own linear matcher. Maps keyed by input are bounded and use `OrderedMap` or
  `OrderedIndex` of Kore, because the hash maps of Wasm have no tree bins.
- **Destinations are checked.** Every URL a client calls, follows or delivers to passes the destination policy:
  schemes, hosts, private networks and every redirect hop. Credentials never leave the origin they belong to.
- **Escape untrusted text exactly once, at the sink.** Every `toString`, problem detail and exception message that
  shows text from a caller writes it through `SafeText` of Kore. Sensitive headers and fields are masked.
- **Foreign code is contained.** Handlers, resolvers, interceptors and authenticators of the caller run inside
  `isolated` of Kore when they cannot suspend and `attempted` when they can; `contained` is gone since Kore 3.0.0.
- **Hide what Java must not reach.** The runtime lives in `internal` packages that `module-info.java` never exports.
- **Every reader and decoder has hostile tests**: truncated, overlong, malformed and nested input, every limit at the
  limit and one past it, and the examples and test suites of the standards.

## Tests

- Kotest `FunSpec` only, Kotest assertions only, no mocking library.
- Tests live in `src/commonUnitTest/kotlin`, which runs on the JVM, on Wasm and on Kotlin/Native, in the package of the
  code they test. Tests that need the JDK live in `src/jvmUnitTest/kotlin` or, in a JVM module, `src/unitTest/kotlin`;
  tests of the JVM and Kotlin/Native together in `src/jvmAndNativeUnitTest/kotlin` and tests of Kotlin/Native alone in
  `src/nativeTest/kotlin`. A real Ktor server in a test runs on CIO, which every target of the server offers; the
  WebSocket tests of the server live in `src/jvmUnitTest/kotlin`, because the test host of Ktor offers no WebSockets on
  Kotlin/Native. A `fixture` folder holds at least two files. Shared test support lives in `kapi-spec-testing` for
  documents, in `kapi-runtime-testing` for generated code and in `kapi-mcp-testing` for tools, never in main code.
- The generator has golden tests: the emitted files byte for byte, their compilation with the Kotlin compiler and
  scenarios that run generated clients against generated servers.
- Every change ships with its tests; a fixed weakness ships with a test that would have caught it.

## Build

- A library module applies exactly one plugin, `id("kapi.kotlin-library")`, `id("kapi.serialization-library")` for a
  multiplatform module with `@Serializable` types, `id("kapi.server-library")` for a module on the JVM
  and Kotlin/Native without WebAssembly or, for a module only the JVM offers, `id("kapi.jvm-library")` or
  `id("kapi.jvm-serialization-library")`, and declares nothing but its description and its dependencies; the Gradle plugin applies
  `id("kapi.gradle-plugin")` and declares its `gradlePlugin { }` block and the Gradle API and TestKit for its tests
  as well, and the BOM applies `id("kapi.bom")`. The Gradle plugin is compiled against the Kotlin that Gradle embeds
  and therefore needs Gradle 9.9 or later; it depends on nothing but the Gradle API at runtime, and the generator runs
  in a worker process on a class path of its own.
- `build-logic` holds no Kotlin classes, no tasks and no Gradle API calls beyond reading the version catalog and
  `BomCheck`, the task behind `kapiBomCheck`. Every
  plugin configures one concern and applies `kapi.base`:

  | Plugin | Configures |
  |---|---|
  | `kapi.base` | The Kreate plugin, the group and the version |
  | `kapi.dependency-locking` | Strict locking of every configuration |
  | `kapi.git-hooks` | The Git hooks |
  | `kapi.trivy` | Every Trivy scan |
  | `kapi.assurance` | The assurance gate and its `ignore` rules |
  | `kapi.standards` | The standards kapi follows, reviewed in `standards.lock` |
  | `kapi.platform` | The JDK, the Kotlin compiler, the `jvm` and native targets, `jvmAndNativeMain` and the Java module name |
  | `kapi.web-platform` | The `wasmJs` target, composed by `kapi.kotlin-library` only |
  | `kapi.web-tools` | Node.js and Yarn for the Wasm target |
  | `kapi.testing` | Kotest and the test suites; every suite gets 30 minutes, because a runner of Windows is several times slower than a workstation and the TestKit builds of the Gradle plugin compile whole projects |
  | `kapi.detekt` | Detekt and its reports |
  | `kapi.coverage` | Kover and its verification |
  | `kapi.api-validation` | The API dump and the semver check |
  | `kapi.docs` | Dokka |
  | `kapi.publish` | The POM, the release guard and the Davils repository |
  | `kapi.archives` | The legal files and the manifest of every archive |
  | `kapi.tool-classpaths` | The version floors on the class paths of the build tools |
  | `kapi.changelog` | The changelog check |
  | `kapi.license-header` | The license header check |
  | `kapi.serialization` | The kotlinx.serialization compiler plugin, composed by `kapi.serialization-library`, `kapi.server-library` and `kapi.jvm-serialization-library` |
  | `kapi.server-library` | A multiplatform module on the JVM and Kotlin/Native without WebAssembly, such as those of the server, with serialization |
  | `kapi.gradle-plugin` | `java-gradle-plugin` on top of `kapi.jvm-library`, for `kapi-codegen-gradle`; its content inspection covers only `runtimeClasspath`, what the plugin ships, because the Kotlin Gradle plugin it compiles and tests against is never shipped (advisories, trust and confusion still cover every class path) |
  | `kapi.bom` | The Java platform of the BOM, its publication and its check |

- Dependencies are declared in `gradle/libs.versions.toml`. Libraries of JetBrains (Ktor and kotlinx included) and of
  Davils (Kore, kaml, konfetti, kollect, kontinuity, krypt, Konnect, kxml, kompress) may be added when they are needed;
  kontinuity is a direct dependency of the client and the server, with safe defaults active, and Konnect and kompress of
  the runtime core; every other dependency needs the approval of a maintainer. Approved: KotlinPoet, in
  `kapi-codegen-core` only.
- Only `repo.davils.com` serves `com.davils`, through `exclusiveContent`; nothing is resolved from `mavenLocal()`.
- After a dependency changes, refresh the locks and the verification metadata in one run and review what changed:

  ```bash
  ./gradlew kreateResolveAndLockAll :build-logic:dependencies --write-locks --write-verification-metadata pgp,sha256 --export-keys --no-configuration-cache
  ```

- kapi builds only with released versions of Kreate and the Davils libraries, trusted by the Davils release key
  `36F578E8AD2D4391E0FA6C18154C625FAD370063`. The one exception for unsigned builds is the exact trust rule of Kreate
  for `-local-SNAPSHOT` builds, which the pipeline removes before every CI build; no other trust rule for unsigned
  or snapshot artifacts is ever added.
- An `ignore` rule of the assurance gate has a reason, the exact module and an expiry no more than six months ahead.
  CRITICAL and HIGH findings can never be ignored.
- Every standard kapi names is declared in `build-logic/src/main/kotlin/kapi.standards.gradle.kts` and reviewed with
  `./gradlew kreateStandardsReview --standard=<id> --note="..."`. Prefer `rfc()`, `draft()` and `github()` over
  `document()`, whose fingerprints differ between machines.
- A new published module is also added to `settings.gradle.kts`, the `aggregate` of `kapi.assurance`, the BOM,
  `.github/CODEOWNERS` and every list of `.github/kotlin-workflow.yml` (reproducible, publish, release, attest), or the
  release silently skips it.

## Kore internals

kapi opts into these `@DavilsInternal` declarations of Kore; Kore changes them only in a major version:
`SafeText.text`, `SafeText.quoted`, `SafeText.REDACTED`, `UriReference` for document URIs and references,
`parseDecimalOrNull` for exact numbers, and `OrderedMap`, `OrderedSet` and `OrderedIndex` for the maps and sets keyed
by input. A new use is added here and to the table of Kore's `AGENTS.md`.

## Public API

The `api/*.api` dumps are the contract. `kreateApiCheck` fails on every unrecorded change and `kreateApiSemverCheck`
on a version that does not match it. A deliberate change is recorded with `./gradlew kreateApiDump` and gets a
`CHANGELOG.md` entry. A breaking change needs a major version and a commit marked as breaking. Deprecate before
removing: `@Deprecated` with a `ReplaceWith`, for at least one minor release. Every module carries the same version.

## Releases

The version lives in `gradle.properties` and nowhere else; `kreateReleaseGuard` refuses every other version. Every
build without a release tag is a `-SNAPSHOT`. A release is a tag without a `v`, such as `1.0.0`, on a commit of `main`.
Snapshots go to `https://repo.davils.com/snapshots`, releases to `https://repo.davils.com/releases`, never to Maven
Central. The pipeline publishes with `publishAllPublicationsToDavilsRepository --no-configuration-cache` and signs
with `ORG_GRADLE_PROJECT_signingInMemoryKey`, `…KeyId` and `…KeyPassword`.

## Git

Work on `develop`, release from `main`. Conventional Commits in English with the module as scope, such as
`feat(openapi): ...` or `build: ...`. Small commits, one concern each. Commit only when asked. No `Co-Authored-By`
trailer and no other attribution to tools or AI assistants.
