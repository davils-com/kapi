# kapi

kapi is the API toolkit of Davils for Kotlin: it reads OpenAPI 3.0, 3.1 and 3.2, Swagger 2.0 and AsyncAPI 3 strictly,
checks them with located diagnostics, validates JSON Schema 2020-12, compares two versions of a document for breaking
changes and generates typed clients, servers, models, mocks, webhooks and WebSocket channels on top of
[Ktor](https://ktor.io). The application hands kapi its own Ktor `HttpClient` or installs kapi in its own Ktor server.
kapi parses YAML and JSON with [kaml](https://github.com/davils-com/kaml), uses [krypt](https://github.com/davils-com/krypt)
for digests, JOSE and mutual TLS and [kontinuity](https://github.com/davils-com/kontinuity) for resilience, reports
through events on [konfetti](https://github.com/davils-com/konfetti) topics, meters and spans in
[kollect](https://github.com/davils-com/kollect) and log records to the `Logger` of `kore-kheck`, and is built on [Kore](https://github.com/davils-com/kore) for use in
enterprise and critical infrastructure. It is published under the [Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `kapi-spec-core` | `com.davils:kapi-spec-core` | Sources, loading within limits, `$ref` resolution with confinement, resolvers, located diagnostics, the severity policy, overlays, writing and the comparison of two versions |
| `kapi-spec-schema` | `com.davils:kapi-spec-schema` | JSON Schema 2020-12 with the dialects of OpenAPI 3.0 and 3.1: a bounded validator and format assertions |
| `kapi-spec-openapi` | `com.davils:kapi-spec-openapi` | OpenAPI 3.0, 3.1 and 3.2: the model, the strict reader, the upgrade of Swagger 2.0, the rules, the check against the official schemas and the comparison |
| `kapi-spec-asyncapi` | `com.davils:kapi-spec-asyncapi` | AsyncAPI 3 with the WebSocket binding: the model, the strict reader, the rules, the check against the official schema and the comparison |
| `kapi-spec-testing` | `com.davils:kapi-spec-testing` | A corpus of documents, hostile documents and an in-memory resolver for tests of readers |
| `kapi-runtime-core` | `com.davils:kapi-runtime-core` | What generated code runs on: codecs, the content codings `gzip`, `deflate` and `br` on kompress, parameter styles, headers, negotiation, credentials, validation with a linear pattern matcher, problem details and the destination policy |
| `kapi-runtime-client` | `com.davils:kapi-runtime-client` | Calls over the `HttpClient` of the application: credentials and OAuth 2, streams, server-sent events, pages, resilience, telemetry and WebSocket sessions |
| `kapi-runtime-xml` | `com.davils:kapi-runtime-xml` | The codec of `application/xml`, `text/xml` and every `+xml` type on kxml, without document type declarations or external entities |
| `kapi-runtime-yaml` | `com.davils:kapi-runtime-yaml` | The codec of `application/yaml`, `application/x-yaml` and every `+yaml` type on kaml, within limits of aliases, depth and size |
| `kapi-runtime-server` | `com.davils:kapi-runtime-server` | The Ktor server plugin, for the JVM and Kotlin/Native: requests read and checked as a whole, negotiation, streaming, authorization, problems and WebSocket channels |
| `kapi-runtime-server-ipc` | `com.davils:kapi-runtime-server-ipc` | The peers of local connections of Konnect as verified peer identities of the kapi server, for the JVM and Kotlin/Native |
| `kapi-runtime-server-tls` | `com.davils:kapi-runtime-server-tls` | The client certificate chains krypt-tls verified for mutual TLS as the verified certificates of the kapi server, for the JVM only |
| `kapi-runtime-testing` | `com.davils:kapi-runtime-testing` | Fake credentials, mock APIs, contract checks and calls of generated server routes without Ktor |
| `kapi-codegen-core` | `com.davils:kapi-codegen-core` | The generator, for the JVM only: audits a document and emits Kotlin with KotlinPoet, with the provenance of every file |
| `kapi-codegen-gradle` | `com.davils:kapi-codegen-gradle` | The Gradle plugin `com.davils.kapi`: generation in an isolated worker, lint, compatibility checks and SARIF reports |
| `kapi-mcp-core` | `com.davils:kapi-mcp-core` | Tools, resources and prompts for the Model Context Protocol, contributed by applications and plugins, and the catalog that checks, approves, audits and runs them |
| `kapi-mcp-operation` | `com.davils:kapi-mcp-operation` | Tools and resources made of the operations of an OpenAPI document, which the generator describes and which call the API through a client of the application |
| `kapi-mcp-server` | `com.davils:kapi-mcp-server` | Offers a catalog over HTTP and over standard input and output, and runs the operations of a server as tools inside its process |
| `kapi-mcp-client` | `com.davils:kapi-mcp-client` | Connects to foreign servers over HTTP or a line of the application, logs in with OAuth 2.0, holds what a server offers to what was approved, and offers it in a catalog |
| `kapi-mcp-client-process` | `com.davils:kapi-mcp-client-process` | Starts foreign servers that are programs on the own machine with knot, talks to them over their standard streams and ends them with the connection |
| `kapi-mcp-testing` | `com.davils:kapi-mcp-testing` | Test support for tools: approvals and audits that remember, a foreign server that says what a test wants, and endpoints served and called in memory |
| `kapi-mcp-protocol-core`, `kapi-mcp-protocol-server`, `kapi-mcp-protocol-client` | `com.davils:kapi-mcp-protocol-core`, `com.davils:kapi-mcp-protocol-server`, `com.davils:kapi-mcp-protocol-client` | What the modules above share: the messages of the protocol and the seam to the official Kotlin SDK. Internal, never named by an application |
| `kapi-bom` | `com.davils:kapi-bom` | The bill of materials of every module |

The readers and the client runtime are Kotlin Multiplatform for `jvm`, `wasmJs`, `linuxX64`, `macosArm64` and
`mingwX64`, written for Kotlin 2.5 or newer; generated models and clients run on every one of them. The server runtime,
`kapi-runtime-server-ipc` and `kapi-mcp-server` run on `jvm` and the three native targets, there on the CIO engine of
Ktor, but not on WebAssembly, which Ktor does not serve. `kapi-mcp-client-process` has the same targets, because
WebAssembly starts no programs. `kapi-runtime-server-tls`, the generator and the Gradle plugin need the JVM and JDK 25;
the plugin needs Gradle 9.9 or newer. Every module is a named Java module on the JVM, such as
`com.davils.kapi.runtime.client`. The native targets link `krypt-primitive`, which needs `libcrypto` of OpenSSL 3 at run
time.

| Target | Differs in |
|---|---|
| `jvm` | `kapi-runtime-server-tls` reads the certificates of a mutual TLS connection |
| `wasmJs` | Clients, models and readers only; no server |
| `linuxX64`, `macosArm64`, `mingwX64` | No `kapi-runtime-server-tls` |

The content codings `gzip`, `deflate` and `br` run on [kompress](https://github.com/davils-com/kompress) on every
target, with no codec of the platform: the server decodes request bodies in them within `maxDecompressedBytes`, a
client decodes the answers in the codings of its `contentCodings` within `maxResponseBytes` and codes its bodies in
its `requestCoding`, and `CodingEncoder` is the `ContentEncoder` of Ktor for the `ContentEncoding` plugin of a client
or the `Compression` plugin of a server.

## Installation

kapi is published to the Davils repository, not to Maven Central. Declare it for the `com.davils` group only, for
plugins and for dependencies:

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.davils.com/releases") }
            filter { includeGroupAndSubgroups("com.davils") }
        }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.davils.com/releases") }
            filter { includeGroupAndSubgroups("com.davils") }
        }
        mavenCentral()
    }
}
```

`com.davils:kapi-bom` pins every module to one version. The code is generated by the Gradle plugin; a Maven build that
uses the readers or a runtime imports the BOM, which manages the JVM artifact of every module:

```xml
<!-- pom.xml -->
<repositories>
    <repository>
        <id>davils</id>
        <url>https://repo.davils.com/releases</url>
    </repository>
</repositories>

<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.davils</groupId>
            <artifactId>kapi-bom</artifactId>
            <version>2.2.0</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.davils</groupId>
        <artifactId>kapi-runtime-client-jvm</artifactId>
    </dependency>
</dependencies>
```

`kapi-runtime-server-tls`, `kapi-codegen-core` and `kapi-codegen-gradle` exist for the JVM alone and keep their name
without `-jvm`.

## Generating code

The plugin reads the documents in `src/main/openapi` and `src/main/asyncapi`, generates in a worker process with a
class path of its own and adds the generated sources and the matching runtimes to the build: models, clients and
senders to `commonMain` of a multiplatform project, which compiles for every target; servers, mocks and receivers to
`jvmAndNativeMain` when the project declares that source set, and to `jvmMain` otherwise; or everything to `main` of a
JVM project. Generated code uses no API of the JVM, so a server compiles for Kotlin/Native as it does for the JVM:

```kotlin
kotlin {
    jvm()
    wasmJs { nodejs() }
    linuxX64()
    macosArm64()
    sourceSets {
        val jvmAndNativeMain by creating { dependsOn(commonMain.get()) }
        jvmMain { dependsOn(jvmAndNativeMain) }
        linuxX64Main { dependsOn(jvmAndNativeMain) }
        macosArm64Main { dependsOn(jvmAndNativeMain) }
    }
}
```

```kotlin
// build.gradle.kts
plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    id("com.davils.kapi") version "2.2.0"
}

kapi {
    openApi("petstore") {
        packageName = "com.example.petstore"
        artifacts {
            client = true
            server = true
        }
        acknowledge("codegen.parameter.reserved-header", "The client sets Accept itself")
        compatibility {
            baseline = file("src/main/openapi/petstore-1.0.0.yaml")
        }
    }
    asyncApi("chat") {
        packageName = "com.example.chat"
    }
}
```

| Task | What it does |
|---|---|
| `kapiGenerate<Name>` | Generates the code of one document; compilation depends on it |
| `kapiLint<Name>`, `kapiLint` | Audit a document exactly as a generation would, without writing code |
| `kapiCompatibility<Name>`, `kapiCompatibility` | Compare a document with its baseline; skipped without one |
| `kapiCheck` | Runs every lint and comparison; `check` runs it |

Every task writes a JSON report and a SARIF 2.1.0 log under `build/reports/kapi/<name>` for code scanning, whose
locations start at the root project. An error fails the build; a warning fails it unless the document's
`acknowledge(code, reason)` accepts it with a reason, and an acknowledgement that matches nothing fails it as well, so
none outlives what it was written for. A comparison fails on every change that breaks the clients, or the providers or
both with `breaking = CompatibilitySide.Providers`, unless the `compatibility` block acknowledges it.

Generated code is deterministic, keeps the rules of this repository and only calls public API of the runtimes, so a
fix of a runtime reaches every generated client and server without a new generation. Models are immutable classes with
`copy`, an `equals` and a `toString` that masks properties marked `x-kapi-sensitive`, and check every rule of their
schema, patterns included. Names, documentation and text of a document become valid Kotlin or are refused; no document
can inject code.

A body of XML is written and read by the codec of `kapi-runtime-xml`, which the client and the server register with
`codecs { xml() }`; its schema must be an object of `components/schemas`, whose name names the root element, and the
generator refuses with `codegen.xml.unsupported` what it cannot map faithfully, such as the attributes, wrapped arrays
and namespaces of the `xml` object, maps and free-form values. `x-kapi-rate-limit` on an operation of OpenAPI, such as
`{requests: 100, period: PT1M, per: principal}`, makes the generated server count the requests per caller, principal
or address in addition to the rate limit of the server. `x-kapi-criticality` on an operation, one of `critical-plus`,
`critical`, `sheddable-plus` and `sheddable`, becomes `Operation.criticality` of the generated server and
`Call.criticality` of the generated client; an operation that streams server-sent events, records or bytes or switches
the protocol is marked `Operation.isStreaming`, and once a document declares a criticality on one operation, the
generator warns about an operation that streams without one with `codegen.criticality.missing`.

### Tools for a model

The artifact `tools` describes operations as tools of the Model Context Protocol, on every platform and without any
other artifact. An operation becomes one when it is marked:

```yaml
paths:
  /pets/{petId}:
    delete:
      operationId: dropPet
      description: Removes a pet from the store for good.
      x-kapi-mcp:
        name: drop_pet
        approval: true
        fixed: { reason: assistant }
```

`x-kapi-mcp` is `true`, `false`, the name of the tool or a mapping of `name`, `title`, `description`, `hints`,
`approval`, `fixed`, `hidden`, and `as: resource` with a `uri`. `toolSelection = ToolSelection.ReadOnly` or
`ToolSelection.All` offers unmarked operations as well, unless they say `false`. What a method says about its effects
holds by default: `GET` only reads, `x-kapi-idempotent` is idempotent and everything else may destroy something. The
schemas of the arguments and the result are self-contained JSON Schema 2020-12, without what only the other side sets.

A marked operation that cannot be a tool, such as one that streams, sends files or speaks XML, fails the build with
`codegen.tool.unsupported`; one that only the selection names is left out with `codegen.tool.omitted`. The generator
also warns about a tool without a description, one that shows a model a value marked `x-kapi-sensitive` and an argument
whose name some models refuse. `kapiCompatibility` reports a tool that goes, gets another name or loses an argument as
a change that breaks clients.

The application adds the tools to a catalog and says how they call the API, always with credentials of its own and
never with those of the model's user:

```kotlin
val catalog = catalog(jsonSchemas()) {
    approvalGate = ApprovalGate { request -> ask(request) }
}
catalog.add(contribution("pets") { operations(PetstoreTools.tools, api) })
```

### Serving tools

`endpoint` offers a catalog over HTTP. It is mounted like any other `Routes`, at the root of the server, so every request
passes the limits, the rate limit, the admission and the authorizers of the application first:

```kotlin
val tools = endpoint(catalog, serverProfile(name = "petstore", version = "1.0")) {
    security(SchemeUse("tools", CredentialSource.Bearer, setOf("tools:use")))
    resource("https://api.example.com/mcp") { authorizationServer("https://login.example.com") }
}

install(Kapi) { authorizer("tools", toolTokens) }
routing { mount(tools) }
```

The endpoint speaks the version 2026-07-28, which needs no session, and the versions before it, which begin with a
handshake. `handshakes` keeps sessions for those (`Sessions`, the default), answers each of their requests alone
(`Stateless`) or refuses them (`Refused`). A session belongs to the principal that began it, is counted, expires and
keeps only so many events for a client that comes back. A request from a web page is refused unless its origin is the
own one or listed in `origins`. With `resource` the endpoint publishes the metadata of RFC 9728 and names it in its
challenges, so a client learns where to get a token.

A tool, a resource or a prompt that needs to know something answers with `InputRequired`: a form or a page for the user,
a text the model of the client shall write (`InputRequest.Sampling`) or the folders it works in (`InputRequest.Roots`).
`CallContext.askable` says what the client can answer. A client of the version 2026-07-28 gets the questions as its
answer and calls again with what was said; an older one is asked over the open connection. What the call needs back
meanwhile travels through the client, encrypted and bound to the caller, the call and a time. Several servers behind one
address need the same keys for that:

```kotlin
val profile = serverProfile(name = "petstore", version = "1.0") {
    questions {
        keys = listOf(currentKey, formerKey)
        timeout = 5.minutes
    }
}
```

Clients that want to know when something changes learn it: which tools, resources and prompts there are, as their caller
sees them, and the contents of a resource that declares `updates`. A client of the version 2026-07-28 listens in an
answer that stays open, an older one in the stream of its session. `subscriptions` of the profile limits how many listen
and how often they hear something, or turns it off.

A call that takes long need not keep its request open. With `tasks()` in the profile it goes on as a task after ten
seconds, for clients that know the extension `io.modelcontextprotocol/tasks`: they ask for the result later, answer the
questions of the tool there and may cancel it. `callTimeout` of the catalog still ends a tool that runs too long.

With `logging()` in the profile a client hears what a call says while it runs, `call.context.log(LogLevel.Info, "...")`,
from the level on it asked for. Without it, or when a client asks for nothing, the server stays silent. Whoever may call
a tool reads what it logs, so nothing belongs there that the result would not say.

Tools made of the operations of the same server need no request over the network. `localCaller` runs them in the
process, with every check they have over HTTP and with the credential of the caller, never with one of the application:

```kotlin
val local = localCaller(server, petRoutes(service)) { scheme("petstoreAuth", via = "tools") }
catalog.add(contribution("pets") { operations(PetstoreTools.tools, local) })
```

`lineServer(catalog, profile).serve(input, output)` offers the same catalog over standard input and output, for a client
that starts its servers itself. Nothing else may write to standard output then. Such a program needs no Ktor:
`apiServer` runs the operations without one. This is a whole server, whose document marks `listPets` and `addPet` with
`x-kapi-mcp` and whose build sets `server = true` and `tools = true`:

```kotlin
class Pets : PetstorePetsService {
    private val pets = MutableStateFlow(listOf(PetstorePet(name = "Rex")))

    override suspend fun listPets(): PetstoreListPetsResponse = PetstoreListPetsResponse.Ok(pets.value)

    override suspend fun addPet(body: PetstorePet): PetstoreAddPetResponse {
        pets.update { known -> known + body }
        return PetstoreAddPetResponse.Created(body)
    }
}

fun main(): Unit = runBlocking {
    val api = localCaller(apiServer(), PetstorePetsRoutes(Pets()))
    val catalog = catalog(jsonSchemas()) { approvalGate = ApprovalGate { ApprovalDecision.AskCaller } }
    catalog.add(contribution("pets") { operations(PetstoreTools.tools, api) })

    val server = lineServer(catalog, serverProfile(name = "petstore", version = "1.0.0"))
    server.serve(System.`in`.asSource().buffered(), System.out.asSink().buffered())
}
```

Most clients take it as an entry of their settings, such as
`{"mcpServers": {"petstore": {"command": "/opt/petstore/bin/petstore"}}}`. `pets_listPets` runs at once, and before
`pets_addPet` the client asks its user. `ApprovalDecision.AskCaller` trusts that client to ask: where the approval must
not depend on it, the gate asks somewhere else.

### Using the tools of other servers

`connection` talks to a foreign server of the Model Context Protocol, in the version 2026-07-28 or, if the server is
older, after a handshake. The first question opens it, and every answer is an `Outcome` with a `RemoteFailure`:

```kotlin
val http = HttpClient(CIO) { followRedirects = false }
val server = remoteServer("issues") { endpoint = RemoteEndpoint.Http("https://mcp.example.com/mcp") }

val issues = connection(http, server) {
    clientName = "my-app"
    clientVersion = "1.4.0"
    login {
        grant = Grant.AuthorizationCode(redirectUri = "http://127.0.0.1:8085/callback", redirect = browser)
        store = keychain
    }
    pins {
        store = approvals
        reviewer = DefinitionReviewer { review -> askThePerson(review.changes) }
    }
}

issues.contribution("issues").onSuccess { offered -> catalog.add(offered) }
```

The contribution stands in the catalog next to the tools of the application, under the same approvals, interceptors and
audit. The hints of a foreign tool do not count unless `isTrusted` is set, so every call needs an approval by default.

- **What was approved is what runs.** The connection keeps a fingerprint of every tool and prompt and of the
  instructions. What a server changes later is left out and refused until the `DefinitionReviewer` approves it.
  `PinTrust` says what needs no review; by default that is only what the server offers the first time.
- **Logging in needs no settings per server.** The connection finds the authorization server (RFC 9728 and RFC 8414),
  introduces the application by `clientMetadataUrl`, by a client the application registered or, if it may, by
  registering one, asks for tokens for this server only (RFC 8707) and asks for more scopes when a tool needs them.
- **A workload logs in without a person.** With `Grant.JwtBearer`, `Grant.ClientCredentials` or `Grant.TokenExchange` the
  connection gets its token by itself, and only from an authorization server `clients` names: a foreign server cannot
  point it at one of its own.
- **Only public hosts over `https` by default.** A server on the machine or in the own network needs `destinations` that
  name it.

A server may ask something back before it answers: a form, a visit to a page, the model of the application or the
folders it works in. It learns only of what the application answers, and a question nobody answers ends the call:

```kotlin
val issues = connection(http, server) {
    answers {
        forms = QuestionHandler { question -> dialog.show(question.server, question.request) }
        links = QuestionHandler { question -> dialog.offer(question.server, question.request) }
        sampling = SamplingHandler { request -> model.answer(request) }
        roots = RootSource { listOf(Root("file:///home/ada/project")) }
    }
    tasks { timeout = 2.hours }
}
```

With `logLevel` the connection asks a server to say what it does while a call runs, and `logs` is a flow of it.

A tool that is offered further in a catalog can hand the question on instead: with `isPassingOn` the call answers with
`InputRequired`, the client of the application asks its user, and the call goes on where it was. The message then begins
with the name of the server. What a server goes on with as a task is followed until its result is there, `tasks` says
for how long and how often, and a task nobody waits for any more is cancelled.

A server may change what it offers while the application runs. `contributions` listens to it and gives a new
contribution every time, so the catalog follows the server:

```kotlin
scope.launch {
    issues.contributions("issues").collect { outcome ->
        outcome.onSuccess { offered -> catalog.replace(offered) }
    }
}

issues.listen(resources = setOf("issues://open")).collect { change ->
    if (change is ServerChange.Contents) reload(change.uri)
}
```

Everybody who listens shares one subscription at the server, which exists only while somebody does. A stream that breaks
is opened again after a pause, and everything the connection knew counts as outdated then. `listening` sets the pauses,
the most resources and how long a subscription lasts. What was approved still holds: a changed tool waits for its review.

Many servers are programs on the own machine that talk over their standard streams. `kapi-mcp-client-process` starts
them with `knot-process`:

```kotlin
val launcher = processLauncher(scope, Dispatchers.IO) { name = "mcp" }
val server = remoteServer("files") {
    endpoint = RemoteEndpoint.Process("/usr/bin/files-server", arguments = listOf("--root", "/srv"))
}

val watched: ProcessLineSettingsBuilder.() -> Unit = {
    environment = environment(Environment.SYSTEM) { filter { include("PATH", "HOME") } }
    log = ProgramLog { entry -> logger.info { entry.text } }
}
val files = connection(launcher, scope, server, line = watched) { clientName = "my-app" }
```

The first question starts the program, a program that ended is started again with the next one, and `close` ends it with
everything it started. It sees no variable of the application that `environment` does not name, and its executable is an
absolute path unless `isSearched` is set. **The program runs with the rights of the application**, whatever its tools
say, so show a command from a file or a plugin to a person and ask before you use it.

`connection(line, name)` talks over a `ServerLine` of the application instead.

### Testing tools

`kapi-mcp-testing` belongs on the class path of tests only. `RecordingApprovals` decides as the test says and
`RecordingAudit` keeps what ran, so a test can say who was asked and what happened after the answer:

```kotlin
val gate = RecordingApprovals.rejecting("not today")
val audit = RecordingAudit()
val catalog = catalog(jsonSchemas()) {
    approvalGate = gate
    this.audit = audit
}
catalog.add(contribution("pets") { operations(PetstoreTools.tools, api) })

catalog.call("pets_drop_pet", arguments)
gate.requests.single().arguments shouldBe arguments
audit.stagesOf("pets_drop_pet") shouldBe listOf(AuditStage.Withheld)
```

`Endpoint.connected` serves an endpoint in memory and calls it through a `Connection`, so the test passes the protocol,
the limits and the authorizers as a client does. It needs the JVM or Kotlin/Native:

```kotlin
endpoint(catalog, profile).connected(headers = mapOf("Authorization" to "Bearer $token")) { connection ->
    val result = connection.call("pets_find_pet", arguments).getOrNull() as ToolResult
    result.structured shouldBe expected
}
```

`fakeServer` is the other side: a server that answers as the test says, also wrongly or not at all, for an application
that uses the tools of others.

```kotlin
val server = fakeServer {
    tools("""{"name":"echo","inputSchema":{"type":"object"}}""")
    on("tools/call") { FakeAnswer.Silence }
}
val connection = connection(server, name = "fake") { callTimeout = 1.seconds }
```

## Calling an API

A generated client takes an `ApiClient` over the `HttpClient` of the application and answers every operation with a
sealed result: one type per declared response, the unexpected ones, the malformed ones and the failures of the call.

```kotlin
val api = apiClient(httpClient) {
    baseUrl = "https://api.example.com/v1"
    credentials = credentials { scheme("bearer", tokens) }
    destinations = destinationPolicy { hosts = setOf("api.example.com") }
    resilience = retryPolicy
}

when (val result = PetstorePetsClient(api).listPets(limit = 20)) {
    is PetstoreListPetsResult.Ok -> show(result.body)
    is PetstoreListPetsResult.Other -> report(result.status, result.body.title)
    is PetstoreListPetsResult.Unexpected -> report(result.status)
    is PetstoreListPetsResult.Malformed -> report(result.status, result.reason)
    is PetstoreListPetsResult.Failed -> report(result.failure)
}
```

The client runtime covers what HTTP offers: every parameter style, content negotiation, JSON, forms, multipart, byte
ranges, conditional requests, streams of records and server-sent events with reconnection, pages, idempotency keys,
`Retry-After` and rate limits, redirects followed only under the destination policy, and OAuth 2 with client
credentials, authorization code with PKCE, the device flow, token exchange, JWT bearer assertions, private key JWTs,
DPoP, mutual TLS and discovery. Every URL a client calls, follows or delivers to passes the destination policy, and credentials never leave
their origin.

`CallRetry.retry` takes a `RetryBudget` of kontinuity that a fleet of clients shares and a `remaining` time, so no retry
outlives the deadline of its call. `CallProtection.throttle` adds the adaptive throttling of Google's book on site
reliability engineering to the protection of a client: once a server answers `429` or `503` to more calls than it
accepts, the client rejects calls locally, except those of `critical-plus`.

A client sends a call that is neither idempotent nor keyed once, unless `unserved` marks the answers that prove the
server did no work, such as a rejection by its admission: then the retry may send it again after such an answer, and
every other answer or failure ends its attempts.

```kotlin
val api = apiClient(httpClient) {
    baseUrl = "https://api.example.com/v1"
    unserved = { answered -> answered.headers["x-rejection"] == "overload" }
}
```

A client logs to the `Logger` of `kore-kheck` set as `logger`, below its child `client`, and is silent by default
(`Logger.None`). It writes only what an operator acts on: a retried attempt, a call its protection refuses, a stream
that ends before its last event and, below the child `resilience`, the transitions of the breaker of its default
protection; the OAuth source writes a discovery that failed below `oauth`. A record that repeats is written at its
first, second, fourth and every further power-of-two occurrence with the count as `kapi.occurrences`. No record shows a
body, a credential, a token or a header such as `Authorization` or `Cookie`.

```kotlin
val api = apiClient(httpClient) {
    baseUrl = "https://api.example.com/v1"
    logger = applicationLogger
}
```

## Serving an API

A generated server is a service interface the application implements and routes it mounts in its Ktor server. The
runtime reads and checks a request as a whole, every parameter, part and field against the rules of its schema, and
answers what breaks the document with a problem detail of RFC 9457 before the service is asked.

```kotlin
class Pets(private val store: PetStore) : PetstorePetsService {
    override suspend fun listPets(limit: Int?): PetstoreListPetsResponse =
        PetstoreListPetsResponse.Ok(store.list(limit ?: 20))
}

fun Application.module() {
    install(TlsPeers) { session { call -> sessionOf(call) } }
    install(Kapi) {
        authorizer("bearer", jwtAuthorizer)
        rateLimit(requests = 1_000, per = 1.minutes)
    }
    routing {
        mount(PetstorePetsRoutes(Pets(store)))
    }
}
```

`TlsPeers` of `kapi-runtime-server-tls` hands only the chain that krypt-tls verified for a mutual TLS connection to the
server, and `IpcPeers` of `kapi-runtime-server-ipc` the process on the other side of a local connection.

Behind a reverse proxy every caller has the address of the proxy, and all callers without a principal share one budget of
the rate limit. `trustedProxies = setOf(IpNetwork.parse("10.0.0.0/24"))` names the proxies whose `X-Forwarded-For` the
server believes, so that each client is counted by its own address; no field of any other caller is believed. A load
balancer on the level of TCP passes no address in a header: hand over the one of its PROXY protocol as
`PeerAttributes.clientAddress`.

`admission(OperationAdmission)` lets the application decide about every request of an operation before its body is
read, such as an adaptive concurrency limit that sheds by `Operation.criticality`: a rejected request costs the server
no more than its header fields, and an admitted one holds its `AdmissionPermit` until the reply is written, which then
learns the time the handler took. `telemetry { attribute("exposure", "mesh"); durationBounds(bounds) }` labels every
span and meter of the server with up to four constant attributes and fixes up to 24 buckets of the request durations.

A request holds its place in `maxConcurrentRequests` while its body arrives, so the server bounds that time: a body
that keeps it waiting for 20 seconds, or arrives with less than 500 bytes per second once it used them up, is answered
with `408 Request Timeout` and gives its place back. `limits { maxBodyStall = 5.seconds; minBodyRate = 4_096 }` changes
both; an upload that keeps the rate may take as long as it needs. The server ends the request and not the connection,
and kapi reads no request before Ktor parsed its header fields, so a proxy in front of the server, or the engine, has to
limit the connections of a client and the time its header fields take, and may hold bodies back until they arrived.

An operation that takes more than the others gets limits of its own: `limits { operation("importArchive") {
maxUploadBytes = 536_870_912 } }` raises the upload of `importArchive` alone, and everything the block does not name stays
as the server has it. A name no operation has goes unnoticed, since the server mounts its operations later; compare
`ServerLimits.operations` with yours.

A reply keeps that place until it is written, however slowly the client reads it. A stream keeps one of the 4,096 places
of `maxConcurrentStreams` of its operation instead. It ends within a second once the client is gone, where the engine
notices it, and in any case when nothing was written for the 5 minutes of `maxStreamIdle`, because the producer is quiet
or the client reads nothing. Server-sent events send a heartbeat every 15 seconds, which `heartbeat` of the server
changes for all of them; give a stream of records or bytes that is quiet for longer a larger `maxStreamIdle`. A stream
whose producer fails closes its connection, or resets its stream over HTTP/2, on CIO and Netty; how another engine of
Ktor ends it is up to that engine.

`rateLimit(requests = 100, per = 1.minutes)` limits what one caller sends to one operation, and with the same numbers
how many credentials and webhook signatures of one address may fail on the whole server before it answers `429` without
checking the next; `authenticationLimit(failures = 20)` sets that number on its own, and `authenticationLimit(null)`
turns it off. The address is the one of the client that `trustedProxies` tells. Behind a proxy or a gateway the server
does not name there all callers share one, so raise that limit or limit failed attempts at the proxy.

`install(Kapi) { logger = … }` makes the server log, below its child `server`, a request its admission refuses, one a
rate limit refuses, one refused because the server is full, one whose caller or signature it cannot authorize or cannot
check, one that breaks the document or a limit and a handler that fails unexpectedly, each counted per operation and
written at its powers of two, with the operation, the status, the problem code or the type of the failure as fields and
never a body, a token, a parameter value or the message of a failure.
Nothing is logged for a request that is served, and nothing at all without a logger.

A server can publish its own description. `document = true` in the `artifacts` block of a document, next to
`server = true`, makes the generated server carry the document it was generated from, and `Routes.document` offers it:

```kotlin
val routes = PetstorePetsRoutes(Pets(store))
val mounted = routes.operations.map { operation -> operation.name }.toSet()
val description: JsonObject? = routes.document?.reducedTo(mounted)
```

`reducedTo` returns the OpenAPI document with the operations named alone and with the components, security schemes and
tags they lead to, so a listener that mounts a part of an API tells nothing of the rest. A name the document does not
have is refused. All routes of one document share one `ApiDocument`, so collect the names of all that a listener mounts
and reduce it once. It is decoded on every call and never before: keep the result, whose text is the same for the same
names and suits an entity tag. kapi adds no route for it, because only the application knows who may see it.

The embedded document is what the generated operations need, as JSON and in one piece, whatever files it was split over:
what a reference finds in another file becomes a component. `servers`, `webhooks` and `links`, every `x-` extension,
comments, `$comment`, `$id`, anchors, `$defs`, unknown keywords of a schema, operations marked `x-kapi-ignore`,
components nothing uses, the addresses of the files and links to documentation that are no `http` or `https` URL are left
out. The `security` of the document is written at each operation that has none of its own. **Everything else is
published as it is written**, such as `info`, the descriptions of operations and schemas, examples and properties marked
`x-kapi-ignore`, so review them before turning it on. The paths are those of the document; routes mounted below a prefix
need `servers` the application adds. A document with `$dynamicRef`, and one of OpenAPI 3.0 whose callbacks refer to a path
item elsewhere, is refused with `codegen.document.unsupported`.

## WebSocket channels

An AsyncAPI document with the WebSocket binding becomes typed channels: a client session and a server session per
channel, sealed messages told apart by their discriminator, the handshake parameters and request and reply by
correlation id.

```kotlin
ChatRoomChannel(api).connect(roomId = "kotlin", nick = "ada") {
    sendSay(ChatSay(text = "Hello"))
    incoming.collect { message -> show(message) }
}
```

A browser lets every page open a WebSocket and sends its cookies along. A channel that authorizes by a cookie, Basic
credentials or a client certificate therefore opens only for pages of the server's own origin; `allowedOrigins =
setOf("https://app.example.com")` in `install(Kapi) { … }` names others, and is needed behind a proxy that rewrites
`Host`.

Client and server need the `WebSockets` plugin of Ktor with limits, or the channel is refused: by default Ktor queues
frames without a limit, so one peer that sends fast or reads slowly could fill the memory.

```kotlin
install(WebSockets) {
    maxFrameSize = 65_536
    channels {
        incoming = bounded(16)
        outgoing = bounded(16)
    }
}
```

`maxFrameSize` must not exceed the `maxFrameBytes` of the channel. The JavaScript engine of the client takes no
`maxFrameSize` and needs `bounded(16, ChannelOverflow.CLOSE)` for `incoming`. A server gives up
on a client that takes or answers nothing for `pingInterval` and `timeout`, serves `maxSessions` channels of an endpoint
at once and cancels a handler `handlerGrace` after its channel ended; `ChannelLimits` holds these limits.

## Reading and comparing documents

The readers can be used on their own. A document is read through a resolver the caller implements; a remote reference
is refused unless the caller allows it, and every finding names its code, the source, the JSON Pointer, the line and
the column.

```kotlin
when (val reading = OpenApi.reader().read(Source.Text(text, DocumentUri("file:///api/petstore.yaml")))) {
    is Reading.Read -> use(reading.document)
    is Reading.Invalid -> reading.diagnostics.forEach(::report)
    is Reading.Malformed -> reading.diagnostics.forEach(::report)
}

val comparison = OpenApi.compare(baseline = released, candidate = current)
if (comparison.isBreakingForClients) comparison.breakingForClients.forEach(::report)
```

## Security

kapi assumes that every document, overlay, request, response, header, token, server-sent event and WebSocket frame may
come from an attacker. Every reader and decoder is bounded by limits with hard ceilings, grammars are hand-written,
patterns of JSON Schema run in a linear matcher of kapi's own, maps keyed by input are balanced trees, untrusted text is
escaped exactly once where it is shown, and code of the application runs contained. [SECURITY.md](SECURITY.md)
describes the threat model, the known limitations and how to report a vulnerability.

## Building

```bash
./gradlew check
```

It needs JDK 25, network access and, for the native tests, OpenSSL 3, such as `openssl@3` of Homebrew on macOS. [AGENTS.md](AGENTS.md) holds the rules every change follows and
[CONTRIBUTING.md](CONTRIBUTING.md) how a change gets in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
