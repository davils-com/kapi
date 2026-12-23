# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 2.0.3 - 2026-12-23

### Fixed

- **Generated code compiles without a warning in a strict project, above all with `visibility = Internal`.** The
  variants of the sealed results, responses and channel messages, the functions of the services and the members of the
  channel sessions of an internal API carried the modifier `public` inside an internal type. With every visibility the
  same was true of the correlations of a channel and the form bodies of a server, and the handler of a channel without
  parameters read a request it never used. The Kotlin compiler reports all of it with extra warnings, so a project
  that treats warnings as errors could not use the code. The generator writes no `public` inside an internal or
  private type now. Tests compile every recorded OpenAPI and AsyncAPI document, public and internal, with explicit
  API, progressive mode, extra warnings and warnings as errors. No declaration changes its effective visibility.

## 2.0.2 - 2026-12-23

### Fixed

- **An API generated with `visibility = Internal` compiles.** The generator wrote `internal` in front of the variants
  of the sealed result of a client operation and of the sealed response of a server operation, which Kotlin refuses
  inside an interface, so every generated client, server, mock and webhook with internal visibility failed to compile.
  The variants carry no `internal` of their own now and stay invisible outside of their module through the internal
  interface that holds them. Tests compile every recorded document as an internal API and prove that another module
  cannot reach the variants. Code generated with the default visibility is unchanged.

## 2.0.1 - 2026-12-17

### Fixed

- **The specification modules read, write and compare documents at their hard depth within the stack of every
  thread (#4).** A document may nest up to `ReadLimits.HARD_DEPTH` (1000) levels, but the readers of OpenAPI and
  AsyncAPI descended through the call stack for every nested schema, value and callback, and so did the upgrade of
  Swagger 2.0, the merge of an overlay update, the writers, the comparison of two versions and `equals`, `hashCode`
  and `toString` of `Element`, `Referable.Inline`, `Value` and `Extensions`. A document at that depth overflowed a
  thread with a small stack, such as a worker of Kotlin/Native, and ended the process instead of being read or
  refused. Every one of these walks descends on the heap through `DeepRecursiveFunction` now, and tests prove each of
  them at the hard depth on a worker thread.

## 2.0.0 - 2026-12-16

kapi runs on Kotlin/Native and logs through `kore-kheck`: the readers, the runtime core, the client, the codecs and the
test support gain the targets `linuxX64`, `macosArm64` and `mingwX64`, the server and its bridge to Konnect become
Kotlin Multiplatform for the JVM and Kotlin/Native, and the generator puts servers, mocks and receivers where both can
compile them. Built with Kotlin 2.5.0, Kreate 5.12.0 and Ktor 3.6.2 on Kore 3.4.1, konfetti 2.1.1, kollect 3.0.0,
kontinuity 3.0.0, Konnect 2.0.0, kaml 1.2.1, kxml 1.1.0 and krypt 2.0.0.

### Changed

- **Breaking: built on the new majors of the Davils libraries.** kapi depends on Kore 3.4.1, konfetti 2.1.1, kollect
  3.0.0, kontinuity 3.0.0, Konnect 2.0.0 and krypt 2.0.0 through `api`, so an application moves to them with kapi:
  the logging API of konfetti, kollect and kontinuity is `kore-kheck`, the output formats of kollect live in modules
  of their own, `Transport.guarded` of kontinuity guards the transport of kollect-otlp, a Unix socket address of
  Konnect is a `FilePath` of katalog-files, and krypt 2.0.0 defaults to the SHA-384 family and post-quantum keys. The
  digest of a document that `SourceDocument.digest` reports stays SHA-256, as documented, whatever the policy of
  krypt defaults to.
- **Breaking: `kapi-runtime-server` and `kapi-runtime-server-ipc` are Kotlin Multiplatform libraries for the JVM and
  Kotlin/Native.** A Gradle build keeps depending on `com.davils:kapi-runtime-server` and resolves the variant of its
  target; a build without Gradle module metadata, such as Maven, depends on `com.davils:kapi-runtime-server-jvm` and
  `com.davils:kapi-runtime-server-ipc-jvm` instead. The server runs on the CIO engine of Ktor on Kotlin/Native.
  `kapi-runtime-server-tls` stays a JVM library, because `krypt-tls` is one.
- **Request bodies are decoded with kompress on every target, and `br` joins `gzip` and `deflate`.** The server no
  longer uses `java.util.zip`: a body coded with `gzip`, `x-gzip`, `deflate` (zlib) or `br` is decoded within
  `maxDecompressedBytes` and the ratio and window that kompress allows; a body beyond them is refused with 413, one
  that is truncated, corrupt, carries trailing data or fails its checksum with 400, and another coding with 415 and
  `Accept-Encoding: gzip, deflate, br`, which used to name `gzip, deflate` only. A body coded with `br`, which was
  refused with 415, is now read.
- **Breaking: `CallFailure` has a new case, `CallFailure.Encoding`,** for an answer in an accepted content coding
  that cannot be decoded, so an exhaustive `when` over `CallFailure` needs a branch for it.
- **Breaking: the generator puts servers, mocks and receivers where the JVM and Kotlin/Native both compile them.**
  `GeneratedPlatform.Jvm` is replaced by `GeneratedPlatform.JvmAndNative`, `LaunchRequest.jvmKotlin` and
  `Generate.jvmKotlin` by `jvmAndNativeKotlin`, and the folder `build/generated/kapi/<name>/jvm/kotlin` by
  `build/generated/kapi/<name>/jvmAndNative/kotlin`. The Gradle plugin adds them and the server runtime to
  `jvmAndNativeMain` and `jvmAndNativeMainApi` of a multiplatform project that declares that source set, and to
  `jvmMain` and `jvmMainApi` otherwise; models, clients and senders stay in `commonMain`, which now compiles for
  Kotlin/Native too. Generated code uses no API of the JVM.
- **Breaking: the server support of `kapi-runtime-testing` moved from `jvmMain` to `jvmAndNativeMain`,** so
  `RouteCalls` and `ReplyContent` work on Kotlin/Native too.
- **The code is free of the new warnings of Kotlin 2.5.0 and of Detekt 2.0.0-alpha.8.** Literal dollar signs of the
  embedded schemas and documents are written in multi-dollar strings instead of `${'$'}`, positional destructurings
  are written in square brackets, such as `val [key, value] = entry`, a `when` whose entries mix braces and single
  expressions braces every entry, and the tests keep their mutable state out of the initializers of their specs, which
  Kotlin 2.5.0 reports as never written ([KT-90674](https://youtrack.jetbrains.com/issue/KT-90674)).
- **Generated models compile without the new warning of the serialization plugin of Kotlin 2.5.0.** The `copy` of a
  model takes its byte properties as plain `ByteString` instead of repeating `@Serializable(with = Base64Serializer)`
  on a parameter, where the plugin ignores it. The serial form of a model is unchanged.

### Added

- **Content codings on kompress.** `kapi-runtime-core` brings `com.davils:kompress-gzip`, `kompress-deflate` and
  `kompress-brotli` as API dependencies. `ContentCoding` names `gzip`, `deflate` and `br`; `decoded` decodes content
  within a limit into an `Outcome` with the `CompressionFailure` of kompress and `encoded` codes it; `CodingEncoder` is
  the `ContentEncoder` of Ktor for the `ContentEncoding` plugin of a client and the `Compression` plugin of a server,
  bounded by `DecompressionLimits`. `ClientSettingsBuilder.contentCodings` makes a client ask for codings in
  `Accept-Encoding` and decode answers in them, within `maxResponseBytes` and as streams; a bomb ends as
  `CallFailure.TooLarge` and a body that is not what its coding says as the new `CallFailure.Encoding`.
  `ClientSettingsBuilder.requestCoding` codes the bodies of calls.
- **Kotlin/Native.** Every module of `kapi-spec`, `kapi-runtime-core`, `kapi-runtime-client`, `kapi-runtime-xml`,
  `kapi-runtime-yaml` and `kapi-runtime-testing` is published for `linuxX64`, `macosArm64` and `mingwX64` besides
  `jvm` and `wasmJs`, and `kapi-runtime-server` and `kapi-runtime-server-ipc` for `jvm` and the three native targets.
  The native targets link `libcrypto` of OpenSSL 3 through `krypt-primitive`.
- **Logging through `kore-kheck`.** `kapi-runtime-core` brings `com.davils:kore-kheck` as an API dependency.
  `ClientSettingsBuilder.logger`, `OAuthSettingsBuilder.logger` and `ServerSettingsBuilder.logger` take a `Logger`,
  `Logger.None` by default, which writes nothing. The client writes a retried attempt, a call its protection refuses
  and a stream that ends before its last event below the child `client`, and hands the child `resilience` to the
  kontinuity environment of its default resilience and protection, which writes the transitions of the breaker; the
  OAuth source writes a failed discovery below `oauth`. The server writes, below `server`, a request its admission
  refuses (`x-kapi-criticality`), one a rate limit refuses, one refused because it serves as many requests as it may
  at once, one whose caller it cannot authorize, one that is not what the document declares and a handler that fails
  unexpectedly. Every record repeats only at its first, second, fourth and every further power-of-two occurrence,
  with the count as `kapi.occurrences`; messages are constant sentences and no record shows a body, a credential, a
  token, a parameter value, the message of a failure or a header such as `Authorization`, `Cookie` or a signature. A
  logger that throws writes nothing and never changes a call or a reply. `LogWriter` and `Occurrences` of
  `kapi-runtime-core` are the `@DavilsInternal` writer the runtime logs through.

### Fixed

- **Validation, compilation and CBOR stay within the stack of every thread at their depth ceilings.** The evaluation of
  a schema, the reading of a value from JSON and YAML, the canonical form behind `const`, `enum` and `uniqueItems`,
  the scan of a schema and the CBOR reader of `kapi-runtime-core` descended through the call stack, so a value or a
  schema at `SchemaLimits.CEILING_EVALUATION_DEPTH`, `CEILING_INSTANCE_DEPTH`, `CEILING_SCHEMA_DEPTH` or
  `Codecs.HARD_DEPTH` overflowed a thread with a small stack, such as the main thread of Windows or a worker of
  Kotlin/Native, and ended the process instead of being validated or refused. They descend on the heap through
  `DeepRecursiveFunction` now, and tests prove every ceiling on a worker thread. The YAML codec reads a document at
  `YamlCodec.HARD_DEPTH` on such a thread too, since kaml 1.2.1 converts deep nodes on the heap as well.

### Migration

- Move the application to Kotlin 2.5.0 and the Davils majors listed above, and replace `GeneratedPlatform.Jvm` and
  `jvmKotlin` where a build reads them.
- A multiplatform project that wants its servers on Kotlin/Native declares a source set `jvmAndNativeMain` between
  `commonMain` and the `jvm` and native targets, as the README shows; the plugin finds it and moves the generated
  servers there.
- Maven builds depend on `kapi-runtime-server-jvm` and `kapi-runtime-server-ipc-jvm`.

## 1.5.0 - 2026-12-11

### Added

- **`ApiClient.bytes(call, opened)` hands over the head of a streamed response before its body.** `StreamOpening`
  carries the status and the headers of the answer that opened the stream, so a caller learns the length, the entity
  tag or the checksum of a download before it reads the first chunk. The receiver runs once and contained: when it
  throws, the call ends as `CallFailure.Aborted` named `opened` without reading the body. A refused answer and a call
  that reached no server do not open a stream and arrive in `StreamEvent.Ended` as before.

## 1.4.0 - 2026-12-04

### Added

- **`ClientSettingsBuilder.unserved` retries a call that is not idempotent when the server proves it did no work.** The
  predicate marks the answers that prove a call reached no handler, such as a rejection by the admission of a server
  before its body was read. With it, a replayable call that is neither idempotent nor keyed runs under `resilience` as
  well, and its retry may send it again only after an answer the predicate accepts; every other answer and every
  failure, even one that could not reach the server, ends its attempts, so nothing that may have reached a handler is
  repeated. Such a call is never in flight twice at once, even under a hedge, and an attempt a stage cancels, such as a
  time limiter, ends its attempts as `CallFailure.TimedOut`. The predicate runs isolated, and one that throws accepts
  nothing. Without it, a call that is not retryable
  is sent once, as before.
- **`Attempt.isUnserved` and `Attempt.isRepeatable`** tell the filter of a retry whether the server proved it did no
  work for an attempt and whether the call may be sent again at all. `CallRetry.isTransient` and `CallRetry.results`
  retry a transient attempt that is repeatable, so a client with the default retry repeats an unserved `429` or `503`
  of a call that is not idempotent. A filter of its own that asks for another attempt after an outcome that ends the
  attempts is answered with that outcome again, without a request.

## 1.3.0 - 2026-12-04

### Added

- **`x-kapi-criticality` tells how important an operation is under load.** An operation declares one of
  `critical-plus`, `critical`, `sheddable-plus` and `sheddable`, the levels of `Criticality` of Kore, and the generated
  server and client carry it as `Operation.criticality` and `Call.criticality`. Only the exact lowercase token is
  read: another case, whitespace, invisible characters, look-alikes, the names of the constants and every value that is
  no text are refused with `codegen.extension.value` and their location.
- **`Operation.isStreaming`** marks an operation whose reply holds the connection: server-sent events, records, bytes
  or a switch of the protocol. Once a document declares `x-kapi-criticality` on one operation, the generator reports an
  operation that streams without one with a located warning of the new code `codegen.criticality.missing`; a
  document without the keyword is read as before.
- **`ServerSettingsBuilder.admission(OperationAdmission)` decides about a request before its body is read.** The
  server asks the admission once the header fields passed its limits and before it reads the body, authorizes the
  caller or applies any other limit. `AdmissionDecision.Rejected` answers at once with its status from 400 to 599, at
  most 16 checked header fields and a problem with the new code `kapi.server.not-admitted`;
  `AdmissionDecision.Admitted` holds an `AdmissionPermit` that the server ends exactly once, with
  `complete(handlerDuration, status)` once the reply is written or with `release()` when the exchange is cancelled or
  breaks first. The admission and the permit run contained, and an admission that fails refuses the request with
  status 500 instead of letting it pass.
- **`TelemetrySettingsBuilder.attribute(name, value)` and `durationBounds(bounds)`.** Up to four constant attributes,
  such as an `exposure` of `mesh`, label every span and every series of `kapi.server.requests`,
  `kapi.server.request.duration` and `kapi.server.channel.sessions`, and up to 24 fixed bounds make the durations of
  every instance aggregate. Keys follow the grammar of kollect and may not take a key of kollect or of the server,
  values are 1 to 64 characters of printable ASCII; anything else is refused with
  `kapi.server.telemetry-attribute-invalid` or `kapi.server.duration-bounds-invalid`.
- **`CallRetry.retry` takes a `budget` and a `remaining` time.** A `RetryBudget` of kontinuity bounds the retries of
  every client that shares it to a share of their calls, and no retry is made whose wait reaches the time the call has
  left. The overload of 1.2 is kept for compiled code.
- **`CallProtection.throttle` throttles a client adaptively.** The `CallThrottle` it builds runs on the
  `AdaptiveThrottle` of kontinuity: once the server answers `429` or `503`, or what `isRejection` names, to more calls
  than it accepts, the client rejects calls locally as `CallFailure.Rejected`, by the criticality of each call, never a
  call of `critical-plus`. `CallProtection.isOverloaded` is the default predicate.
- **`ServerSettingsBuilder.entropy`** is the source of the random waits a server asks refused callers for; the secure
  randomness of the platform by default.
- **The comparison of two documents reports `operation-criticality`** when an operation declares, raises, lowers or
  removes its `x-kapi-criticality`, as information for both sides.

### Changed

- **`OVERLOADED` answers carry a jittered `Retry-After`.** The `503` of an operation that serves as many requests as
  `maxConcurrentRequests` allows asks its caller to come back after one to three seconds, drawn from the entropy of the
  server, so refused callers do not return all at once.
- **`Operation` takes an optional `criticality` and `isStreaming`.** The constructors of 1.1 and 1.2 are kept for
  compiled code.
- **Foreign code that cannot suspend runs in `isolated` of Kore**, which contains the cancellations it throws, instead
  of `contained`, which Kore 3 removed.
- **Built with Kore 3.1.0, kontinuity 1.4.0 with its new `kontinuity-adaptive`, kollect 1.3.0, konfetti 1.2.1, kaml
  1.1.2 and kxml 1.0.3.**

## 1.2.0 - 2026-11-27

### Added

- **Every call of a client is protected by a circuit breaker.** `ClientSettingsBuilder.protection` is a policy of
  kontinuity that every call runs under, idempotent or not, and every attempt of a retried one; without one, the
  default protection is a circuit breaker of `CallProtection` that stops sending once half of the recent calls could not
  reach the server, timed out or ended with 500 to 599, and ends a refused call as `CallFailure.Rejected`.
  `isDefaultProtection = false` turns it off. Only retryable calls run under `resilience` as well, so a call that is not
  idempotent is never sent twice.
- **`OAuthSettingsBuilder.metadataLifetime`.** The metadata of an issuer is kept in a cache of kontinuity for an hour by
  default, at most a day, loaded once for concurrent callers, and discovered again once it expired; metadata that could
  not be discovered is never kept.
- **`kapi-runtime-xml`, the XML codec on kxml.** `codecs { xml() }` reads and writes `application/xml`, `text/xml` and
  every `+xml` type with the hardened reader of kxml. Document type declarations are always refused, so no entity is
  expanded and no external resource is loaded. It reads within `XmlLimits` (64 levels and 16 MiB by default, at most
  the hard ceilings of `Codecs`) and lets the `charset` of the media type take precedence as RFC 7303 orders it.
- **`kapi-runtime-yaml`, the YAML codec on kaml.** `codecs { yaml() }` reads and writes `application/yaml`,
  `application/x-yaml` and every `+yaml` type of RFC 9512 through the JSON data model of the codecs, so a value reads in
  YAML as it does in JSON. Aliases, depth and size are bounded by `YamlLimits`, and repeated keys, unknown tags and more
  than one document are refused.
- **`kapi-runtime-server-tls`, the peers of mutual TLS of krypt.** The plugin `TlsPeers` puts the path that the trust
  manager of krypt-tls validated for a connection into `PeerAttributes.certificates`, so an authorizer trusts
  `PresentedCredential.Certificate`. It never takes a chain krypt did not verify, and removes certificates an earlier
  plugin put into the call.
- **Bodies of XML in generated clients and servers.** A body of `application/xml`, `text/xml` or a `+xml` type with a
  schema is written and read by the XML codec, its model named after its component. `codegen.xml.unsupported` refuses,
  with its location, what XML cannot carry faithfully: the attributes, wrapped arrays, names and namespaces of the `xml`
  object, maps, free-form values, unions and nested arrays.
- **`x-kapi-rate-limit`.** An operation declares `{requests, period, per: caller | principal | address}`, and the
  generated server enforces it through `OperationRateLimit` in addition to the rate limit of the server, answering
  `429 Too Many Requests` with a `Retry-After`. Malformed values and values beyond 1,000,000 requests or one day are
  refused with a located diagnostic.
- **`CallBuilder.encoded(body)`** sends the body a codec of the client wrote and refuses the call with
  `CallFailure.ParameterRefused("body")` when none wrote it.

### Changed

- **Server-sent events reconnect through a retry of kontinuity.** The waits, the `retry` of the server, `Last-Event-ID`
  and the `ClientEvent.Reconnecting` of every reconnection are unchanged, and a stream reconnects as often as its
  `Reconnection` allows, beyond the attempts one retry of kontinuity takes.
- **The DPoP nonces of a client are kept in a cache of kontinuity**, for at most ten minutes and 64 origins, the one
  used least recently giving way instead of all of them being dropped once the 65th origin arrived.
- **`Operation` takes an optional `rateLimit`.** The constructor of 1.1 is kept for compiled code.
- **XML bodies are no longer bytes.** A body of XML with a schema used to be generated as `ByteString`; it is now typed
  and read through the XML codec, which client and server register with `codecs { xml() }`. An XML body without a
  schema stays bytes.
- **Built with kxml 1.0.1, the serialization of kaml 1.0.1, krypt-tls 1.2.0 and the circuit breaker and cache of
  kontinuity 1.2.0.**

## 1.1.0 - 2026-11-27

### Added

- **`kapi-runtime-server-ipc`, the peers of local connections.** The plugin `IpcPeers` hands the process on the other
  side of a Unix domain socket or a Windows named pipe of `konnect-ipc-server` to the kapi server as
  `PeerAttributes.identity`, so an authorizer trusts `PresentedCredential.Peer`; `IpcPeer.toPeerIdentity()` names its
  user and process.
- **Every operation is protected by default.** A bulkhead of kontinuity lets one operation serve at most
  `ServerLimits.maxConcurrentRequests` (512 by default) requests at once and refuses the next one at once with
  `503 Service Unavailable` and `kapi.server.overloaded`. `ServerSettingsBuilder.rateLimit(requests, per)` limits each
  caller, its principal or else its address, with a keyed rate limiter of kontinuity and answers `429 Too Many
  Requests` with `kapi.server.rate-limited` and a `Retry-After`.
- **Cached keys and an in-memory replay guard.** `KeySource.cached(source, lifetime)` hands out the keys of a source,
  such as a JWKS, for their lifetime from a cache of kontinuity, loads them once for every caller and keeps no
  failure; `ReplayGuard.inMemory(maxEntries)` remembers accepted signatures until they expire.
- **A client retries by default.** Without its own `resilience`, a client runs its retryable calls under a retry of
  `CallRetry` with three attempts, a jittered exponential backoff and the waits the server asks for, reporting through
  the meters, the tracer and the event bus of the client; `isDefaultResilience = false` tries every call once.
- **Addresses of Konnect.** `IpAddress.toKonnect()` and `IpAddress.of(address)` convert to and from the addresses of
  Konnect.

### Changed

- **The destination policy reads and classifies addresses with Konnect 1.2.0.** The parser of IP addresses and the
  list of blocks that are not public are gone; an address counts as public when Konnect finds it globally reachable
  in the IANA special-purpose registries, and an IPv4 address embedded in a mapped, a NAT64 or a 6to4 address is
  still judged by itself.
- **The formats `ipv4` and `ipv6` of JSON Schema are checked by Konnect.**
- **The events of the client, of OAuth and of the server reach the bus through the `Emitter` of konfetti 1.1.0.**
- **Built with Kreate 5.5.2 and Gradle 9.9.2 on Kore 2.5.0, konfetti 1.1.0, kollect 1.1.0, kaml 1.0.1, krypt 1.2.0,
  kontinuity 1.2.0 and Konnect 1.2.0**, with Ktor 3.6.1 and kotlinx-io 0.9.3.

## 1.0.0 - 2026-11-24

The first version of kapi: the API toolkit of Davils as an open source library under the Apache License 2.0. It reads
OpenAPI 3.0, 3.1 and 3.2, Swagger 2.0 and AsyncAPI 3 strictly, validates JSON Schema 2020-12, compares two versions of
a document and generates typed clients, servers, models, mocks, webhooks and WebSocket channels on top of Ktor 3.6, for
Kotlin on the JVM and on `wasmJs`, built with Kreate 5.4.1 on Kore 2.3.2, kaml 1.0.0, krypt 1.0.0, kontinuity 1.0.0,
konfetti 1.0.0 and kollect 1.0.0 and published to `https://repo.davils.com`. The code comes from the OpenAPI stack of an
internal Davils project and is hardened for critical infrastructure on the way, including an independent security
audit of every module before this release.

### Added

- **The reading of documents** `kapi-spec-core`: text and located sources, suspending resolvers of the application
  with remote references refused unless a resolver allows them, loading through kaml within `ReadLimits` and their
  hard ceilings, `$ref` resolution with confinement, hop and document limits and cycle detection, diagnostics that
  name their code, severity, source, JSON Pointer, line, column and snippet, the severity policy, Overlays 1.0 and the
  writing of documents.
- **JSON Schema** `kapi-spec-schema`: `JsonSchema` compiles and validates JSON Schema 2020-12 with the dialects of
  OpenAPI 3.0 and 3.1 over YAML nodes and JSON elements, within budgets for steps, depth, instance size and errors,
  with format assertions, `$ref` and `$dynamicRef`, `unevaluatedItems` and `unevaluatedProperties`, the outputs
  `Flag` and `Basic`, and patterns in the linear matcher of the core runtime.
- **OpenAPI** `kapi-spec-openapi`: `OpenApi.reader()` reads OpenAPI 3.0, 3.1 and 3.2 strictly and upgrades Swagger
  2.0, with the model, typo suggestions for unknown fields, the rules, the check against the official schemas,
  overlays and the writer.
- **AsyncAPI** `kapi-spec-asyncapi`: `AsyncApi.reader()` reads AsyncAPI 3 strictly with the WebSocket binding, with
  the model, the rules, `Document.effective` for operations and messages with their traits applied, and the writer.
- **Test support for readers** `kapi-spec-testing`: a corpus of OpenAPI documents, hostile documents and an in-memory
  resolver.
- **The core runtime** `kapi-runtime-core`: codecs for JSON, CBOR, text, forms, multipart and octet streams within
  limits, parameter styles, header fields such as `Link`, `Retry-After`, `Content-Disposition`, `Cache-Control` and
  `Idempotency-Key`, content negotiation by RFC 9110, entity tags and preconditions, byte ranges, server-sent events,
  JSON Lines and JSON text sequences, digest fields of RFC 9530, problem details of RFC 9457, credentials and
  `Secret`, validation with `Constraints` and exact `Decimal`s, and the destination policy against server-side
  request forgery.
- **The server runtime** `kapi-runtime-server`: the Ktor plugin `install(Kapi)` and `mount(routes)` read and check a
  request as a whole within limits for bodies, header fields, queries, multipart bodies and decompression, negotiate
  the reply, stream bodies and server-sent events, answer conditional and range requests, authorize with API keys,
  Basic, JWTs through krypt, token introspection and client certificates, verify webhooks with HTTP message signatures
  of RFC 9421 and digests of RFC 9530, answer with problem details, serve WebSocket channels and report through
  kollect and konfetti.
- **Test support for generated code** `kapi-runtime-testing`: fake token sources and clocks, mock APIs that record
  every exchange, a fake authorization server, contract checks against a document, and `Routes.call` for generated
  server routes without Ktor.
- **The bill of materials** `kapi-bom` with every module of kapi.
- **The compatibility check of the Gradle plugin**: `openApi("pets") { compatibility { baseline = file(...);
  breaking = CompatibilitySide.Clients; acknowledge(code, reason) } }` registers `kapiCompatibility<Name>`, which
  `kapiCompatibility`, `kapiCheck` and `check` run. It reads the document and its baseline with the confined
  resolver of the document, compares them with `OpenApi.compare` or `AsyncApi.compare` in the isolated worker of the
  generator through `Launcher.compare`, and fails on every change that breaks the chosen side unless it is
  acknowledged with a reason; every other change is a note, with the level `note` in the SARIF log. Without a
  baseline the task is skipped.
- **The build** of kapi with Kreate 5.4.1: one module per concern, one convention plugin per concern, strict
  dependency locking and verification, Detekt with every rule over main and test sources, Kover at 97 %, the API and
  semver check, Trivy, the standards audit and the assurance gate.
- **The client runtime** `kapi-runtime-client`: `ApiClient` and the `apiCall` DSL over the Ktor `HttpClient` of the
  application, with an interceptor chain, credentials, the destination policy for every URL and redirect hop,
  controlled redirects, retries with `Retry-After`, `RateLimit` and idempotency keys through kontinuity, conditional
  and range requests, streams, server-sent events with resumption, NDJSON and JSON text sequences, pages by cursor,
  offset, number and `Link`, multipart and form bodies, OAuth 2 token sources (client credentials, refresh,
  authorization code with PKCE, device authorization, token exchange, JWT client authentication, DPoP, discovery and
  revocation), WebSocket channel sessions, and spans, meters and events in kollect and konfetti.
- **The generator** `kapi-codegen-core`: `Codegen.openApi { }` turns an OpenAPI 3.0, 3.1 or 3.2 document into
  Kotlin on the kapi runtimes, with the provenance of every file: models with kotlinx.serialization, Kore validation
  and the wire types of the core runtime; clients on `ApiClient` with a sealed result per operation, typed
  `NotModified` for conditional requests, streams, server-sent events and pages; servers as `Routes` with a service
  interface and sealed responses, mounted with `mount(...)`; mocks on the server runtime; senders and receivers of
  webhooks and callbacks. The `QUERY` method and `querystring` parameters of OpenAPI 3.2 are generated, and every
  text of a document is escaped where it is written, invisible characters included.
- **The launch contract** of the generator for the Gradle plugin: a run reads an OpenAPI or an AsyncAPI document,
  chosen by `LaunchKind`, through a resolver confined to its root, and `Launcher.lint` audits a document exactly as a
  generation does but writes only the JSON report and the SARIF log, with the outcome `Audited`.
- **The Gradle plugin** `com.davils.kapi` (`kapi-codegen-gradle`): `kapi { openApi("petstore") { } }` and
  `asyncApi("chat") { }` register `kapiGenerate<Name>`, which generates in a process-isolated worker into
  `commonMain` and `jvmMain` of a multiplatform project or `main` of a JVM project and adds the runtimes, and
  `kapiLint<Name>`, which audits without writing code; `kapiLint` and `kapiCheck`, which `check` runs, aggregate
  them. Both tasks are cacheable and relocatable, write a JSON report and a SARIF log, and fail on every error, every
  unacknowledged warning and every acknowledgement without a reason or a matching warning. `generatorClasspath` and
  `runtimes { enabled = false }` let a build bring its own generator and runtimes.
- **The structure check of AsyncAPI**: `StructureCheck.ReaderAndOfficialSchema`, the default of `AsyncApi.reader {
  structure = ... }`, validates the root document against the official JSON Schema of AsyncAPI 3.0.0
  (`asyncapi/spec-json-schemas` 6.11.1, embedded unchanged and recorded in `NOTICE`) and reports
  `asyncapi.structure.schema` only where the reader has not reported yet, leaving references, boolean schemas and
  schemas of other formats, such as Avro, to the reader. The rules add `asyncapi.operation.key-duplicate` for one
  operation listed under several keys of
  `operations` and `asyncapi.security.reference-placement` for a security requirement that refers outside
  `components/securitySchemes`.
- **The comparison of two versions of a document** in `kapi-spec-core`: `Comparison` of `Change`s, each with a stable
  code, a message, its places in the baseline and the candidate and its `Impact` (`Breaking`, `NonBreaking` or `Info`)
  for clients and for providers, configured by `ComparisonBuilder` within `ReadLimits`, and the `@DavilsInternal` JSON
  Schema comparison `SchemaComparison` over `SchemaView`s, with `FixedSchemaView` for boolean schemas, that OpenAPI
  and AsyncAPI share: types and nullability,
  bounds, patterns, formats, enums, constants, properties, required properties, additional properties, items and
  alternatives, judged by the direction the data flows in, bounded in depth, reference hops, steps and changes, and
  safe against cyclic schemas.
- **The comparison of two OpenAPI documents**: `OpenApi.compare(baseline, candidate) { limits { } }` reports, with the
  codes of `CompatibilityCodes` (`openapi.compatibility.<rule>`), removed and added servers, paths and operations,
  renamed path parameters, changed operation ids, deprecations, removed, added, newly required and optional parameters
  and their serialization, request bodies and their media types, removed and added response statuses, media types and
  headers, security that is added, removed or needs other scopes, changed security schemes, and every change of the
  schemas of parameters, bodies and headers, judged as requests or responses. References are followed through the
  targets of each document within the limits of a reading.
- **The comparison of two AsyncAPI documents**: `AsyncApi.compare(baseline, candidate) { limits { } }` reports, with
  the codes of `CompatibilityCodes` (`asyncapi.compatibility.<rule>`), removed and added servers, channels, operations
  and messages, changed server and channel addresses, actions, channels of operations, content types and bindings,
  security that is added or removed, and every change of the payloads and headers of messages, with traits applied,
  judged by whether the application sends or receives them; schemas of other formats, such as Avro, are compared as
  written.

- **Schema rules for every input of a server**: generated servers check `minimum`, `maximum`, `multipleOf`,
  `minLength`, `maxLength`, `pattern`, `minItems`, `maxItems`, `uniqueItems`, the values of an enum and the rules of
  every item for parameters, the whole query string, the parts of a multipart body and the fields of a form before the
  service is asked, through the optional `rule: ValidationScope.(T) -> Unit` of `Input.value`, `items`, `fields`,
  `queryString`, `part`, `partItems` and `field`, and answer a violation with a problem with status 400 under the path
  of the input, such as `query.limit`.
- **Methods as written** (RFC 9110 §9.1) in every runtime: `apiCall` sends a method exactly as written and refuses
  one that is no token, `Operation` and `Request.of` serve any token, so a custom method `purge` of
  `additionalOperations` is no `PURGE`, and the mock API and the contract check match methods exactly.
- **The linear pattern engine** of `kapi-runtime-core`, `com.davils.kapi.runtime.core.pattern`: `Pattern.compileOrThrow`
  compiles a pattern once and `Constraints.matches` checks a text against it, so JSON Schema, generated models and the
  samples of mocks never run a `Regex` of the platform on a pattern of a document.
- **Shared HTTP helpers** of the core runtime: `FieldSyntax` for tokens and field values, `HttpStatus` with the status
  codes and their classes, `Headers.joined` and `Codecs.decode` for a parsed `MediaType`.
- **Typed streams, parts and channels** in the server runtime: `ReplyBuilder.events(serializer, items)` for typed
  server-sent events, `Input.part`, `Input.partItems` and `Input.field` that decode through the codecs of the server,
  an `admission` hook on `ChannelEndpoint` that refuses an invalid handshake before the upgrade,
  `ChannelSession.request` with a `Correlation` and `ChannelLimits.maxHeldMessages`, and `Request.of { }` to build a
  request without Ktor.
- **Query strings, correlation and byte ranges** in the client runtime: `CallBuilder.queryString` for a `querystring`
  parameter of another media type than a form, `ChannelSettings.toBuilder`, `Correlation.json` over the JSON of
  messages, DPoP proofs on WebSocket handshakes, `CallFailure.Unsent` for an interceptor that never sends, and
  `RangeOutcome.Ranges.parts` with the parts of a `multipart/byteranges` answer.
- **Server tests without Ktor**: `Routes.call` of `kapi-runtime-testing` calls the operations of generated server
  routes with a request of `Request.of`, and `Reply.content`, `Reply.text`, `Reply.mediaType` and `Reply.decoded` read
  the reply.
- **Closing builders**: every builder of the DSLs closes after its first `build()` or `validate()`, so a change
  afterwards throws an `IllegalStateException` instead of being lost silently.
- **Generated models** are regular classes with hand-written `equals`, `hashCode` and `toString`, which masks every
  property marked `x-kapi-sensitive`, and a `copy` with named parameters; a pattern the engine refuses is refused at
  generation with a located `codegen.schema.unsupported`.
- **Generated KDoc** from the `title`, `summary` and `description` of a document for models, properties, enums,
  unions and the functions of clients, senders and services, escaped for KDoc.
- **OpenAPI 3.2 in the generator**: a `querystring` parameter of a form or of JSON, and the operations of
  `additionalOperations` with their method exactly as the document names it.
- **Generated servers** stream typed server-sent events, read parts and fields through the codecs of the server and
  validate them under `body.<name>`.
- **Generated WebSocket channels** check the parameters of a handshake before the upgrade, generate
  `request<Operation>` for a request the server sends with a reply and correlation ids, and pair the requests of a
  client with `Correlation.json`, which reads each id by the discriminator of its message.
- **Safe diagnostics**: the generator shows every text of a document quoted and escaped through `SafeText` of Kore,
  exactly once, and locates every finding, also of a partial document.
- **Balanced maps for document input**: the specification modules and JSON Schema keep every map keyed by document
  input in Kore's balanced trees, which Wasm needs against keys whose hash codes collide, and hold every public map,
  list and set as an immutable copy; `KeyedMap`, `frozen()`, `frozenSet()` and keyed counterparts of `toMap`,
  `associate`, `associateBy`, `groupBy`, `distinctBy` and `filter` are `@DavilsInternal` API for the other modules,
  and `HostileDocuments.collidingKeys` and `collidingKeysDocument` of `kapi-spec-testing` test them.
- **Shared resolution of references**: `UriResolution`, `PointerTree` and the views of the comparison live in
  `kapi-spec-core` as `@DavilsInternal` API that the readers of OpenAPI and AsyncAPI and the generator share.
- **Documents and JSON Schema hardened after an audit**: overlays can no longer crash a reading or grow a document past
  `maximumNodes` and `maximumDepth`; resolvers of the application run contained and a failure becomes `*.load.failed`;
  a text source is sized before it is encoded; typo suggestions skip fields of a far length; comparisons charge a step
  for every property and stop recording seen changes once full; AsyncAPI traits that would copy more than the
  document may hold are refused with `asyncapi.trait.too-large`; patterns are charged for every state and character
  they run and compile at once for a repeated body without states; annotation tracking is charged for every item it
  tracks; and a validation stops at the error that passes `maximumErrors`.
- **Runtimes hardened after an audit**: path parameters are read from the route only, never from a query field of the
  same name; credentials in header fields of their own are dropped like `Authorization` on a redirect to another
  origin; a cookie credential must be a cookie value; an OAuth 2 authorization response that repeats `code`, `state` or
  `iss` is refused and `iss` is required when the server announces it by RFC 9207 (`ServerMetadata.isIssuerReturned`);
  answers of an authorization server never show their content; codecs of the application run contained; a WebSocket
  channel is refused when the `WebSockets` plugin of Ktor reads frames larger than the channel allows, with
  `CallFailure.ChannelFramesUnbounded` on the client and an exception of `mount` on the server, so set its
  `maxFrameSize`; webhook signatures must cover a `Content-Digest` that matches the body
  (`SignaturePolicy.isContentBound`) and a `ReplayGuard` in `SignaturePolicy.replays` refuses replays; producers of
  streamed replies run contained and as the authorized caller, and a failing one breaks the response; and unique
  strings, numbers and enums are checked by sorting instead of hashing.
- **The generator hardened after an audit**: AsyncAPI payload models write the origin of their schema only into
  `@DavilsGenerated`, so a pointer with `*/` cannot inject code; hidden characters in raw strings keep their value as
  `${'\uXXXX'}` templates; and the file resolver refuses a `file` URI that names a host, which Windows reads as a
  network share, and confines a path to its root before it touches the file system.
