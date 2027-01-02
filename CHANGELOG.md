# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 2.3.0 - 2027-01-02

### Added

- **`kapi-mcp-core`, tools for the Model Context Protocol**: `contribution("files") { tool("read") { … } }` declares
  tools, resources, resource templates, prompts and foreign servers as one immutable value, and a `Catalog` takes such
  values at run time, replaces them in one step and lets running calls end before one leaves. The module has no
  transport and no dependency on Ktor, so plugins can contribute to the catalog of their host.
- A tool that changes something runs only after an approval. `ApprovalPolicy` decides which calls need one,
  `ApprovalGate` asks, and without a gate such a call is refused. An approval counts once and for exactly that call.
- The catalog checks arguments and results against the schemas of a tool, limits time, size, depth and concurrency, for
  each principal and all together, runs `CallInterceptor`s, writes an audit record before and after every call and
  never passes the text of an exception on.
- **The artifact `Tools`**, off by default and `tools = true` in the `artifacts` block of the Gradle plugin: the
  operations of a document marked with `x-kapi-mcp` become tools and resources of the Model Context Protocol.
  `toolSelection` offers every operation that only reads, or all of them. It generates common Kotlin, needs no other
  artifact and leaves the output unchanged when it is off.
- **`kapi-mcp-server`**: `endpoint(catalog, profile)` offers a catalog over HTTP as `Routes`, in the version 2026-07-28
  and in those that begin with a handshake, behind the limits and authorizers of the server. It checks the origin of a
  request, binds sessions to their principal and publishes the metadata of a protected resource (RFC 9728).
  `lineServer` offers it over standard input and output, and `localCaller` runs the operations of a server as tools
  inside its process with all their checks.
- A server asks its client when a call answers with `InputRequired`: the user with a form or a page, the model with
  `InputRequest.Sampling`, or for its folders with `InputRequest.Roots`. In the version 2026-07-28 it does so with an
  answer the client comes back for, whose state is encrypted and bound to the caller, the call and a time, and in older
  ones over the open connection. `questions` of a `ServerProfile` sets the keys, the time and the number of rounds. An
  answer that is there within `EndpointSettings.streamAfter` is plain JSON instead of a stream.
- A call says what it does while it runs with `CallContext.log`. A server whose `ServerProfile` declares `logging()`
  passes that on to clients that ask for it, from their level on and up to `LoggingSettings.maxEntries` per request. A
  connection asks with `logLevel` and offers what it hears as `Connection.logs`.
- A server tells its clients when the tools, resources or prompts their caller sees change, and when a resource with
  `updates` does: over `subscriptions/listen` in the version 2026-07-28, and in older ones over the session with
  `resources/subscribe`. `subscriptions` of a `ServerProfile` limits the listeners, their resources and how often they
  are told, and `maxListening` there and in `SessionLimits` how long an authenticated client listens before it shows its
  token again. `SessionLimits.maxRequests` bounds the requests a session has open at once. `Catalog.updatesOf` stays with a URI whose contribution is replaced or comes back.
- A call that takes long goes on as a task (extension `io.modelcontextprotocol/tasks`) where a `ServerProfile` declares
  `tasks()`. The client asks for its result, answers its questions, cancels it or listens for its changes; it belongs to
  the principal that began it, and the server limits how many there are and how long it keeps them.
- **`kapi-mcp-client`**: `connection(http, server)` uses the tools, resources and prompts of a foreign server in the
  version 2026-07-28 and in those that begin with a handshake, and `Connection.contribution` offers them in a catalog.
  It logs in with OAuth 2.0 and finds what it needs for that by itself, for a person or for a workload, keeps a
  fingerprint of every definition and refuses what a server changed until it is approved. `ConnectionLimits` bounds what
  a server can make it hold, pins included. `ServerLine` carries the same over a line of the application.
- A connection answers what a server asks before it goes on: `answers { }` takes a `QuestionHandler` for forms and one
  for links, a `SamplingHandler` for the model of the application and a `RootSource`. A server learns only of those the
  application sets. With `isPassingOn` a question goes to whoever made the call instead, as `InputRequired`.
  `ConnectionEvent.Asked` tells of every question.
- A connection follows a call a server goes on with as a task to its result, answers its questions and cancels it when
  nobody waits for it any more. `tasks { }` sets how long and how often it asks, or turns it off.
- A connection hears what a server says by itself: `Connection.listen` is a flow of `ServerChange`, and
  `Connection.contributions` one of contributions, with which a catalog follows a server. It uses `subscriptions/listen`
  in the version 2026-07-28, and the stream of the session and `resources/subscribe` in older ones. `listening { }` sets
  the limits. A resource offered further in a catalog tells of its changes there as well.
- **`kapi-mcp-client-process`**: `connection(launcher, scope, server)` uses a server that is a program on the own
  machine, over its standard streams. It starts the program with `knot-process` and only the
  variables it was given, limits its messages, its starts and what it writes to its standard error, and ends it with
  everything it started.
- `apiServer { }` makes the server that runs operations inside the process for an application without Ktor, such as a
  program that offers its own operations as tools over standard input and output.
- **`kapi-mcp-testing`**, test support for tools: `RecordingApprovals` and `RecordingAudit`, `fakeServer`, which answers
  a connection as a test says, and `Endpoint.connected`, which serves an endpoint in memory and calls it as a client.
- `AuthorizationDiscovery` finds the authorization server of a protected resource (RFC 9728, RFC 8414) and registers
  clients (RFC 7591), `AuthenticationChallenge` reads `WWW-Authenticate`, `OAuthSettings.resource` names the audience of
  a token (RFC 8707), and `OAuthTokens.heldToken` and `OAuthTokens.widen` read a token without a request and ask for
  more scopes.
- `Grant.JwtBearer` trades a signed JWT for an access token (RFC 7523), such as the one a cloud gives a workload, and
  `TokenTypes.ID_JAG` lets a token exchange ask an identity provider for an assertion another authorization server
  takes. A `when` over `Grant` without an `else` needs the new case, and so does one over `Discovery` for
  `Discovery.Any`.
- `kapi-mcp-protocol-core`, `kapi-mcp-protocol-server` and `kapi-mcp-protocol-client`, the internal seam to the official
  Kotlin SDK of the protocol.
- **`kapi-mcp-operation`**: `contribution("pets") { operations(PetstoreTools.tools, api) }` turns such descriptions into
  tools that call the API through an `ApiClient` with credentials of the application. `jsonSchemas()` checks arguments
  and results with `kapi-spec-schema`.
- `codegen.tool.unsupported`, `codegen.tool.omitted`, `codegen.tool.description`, `codegen.tool.sensitive`,
  `codegen.tool.argument` and `codegen.tool.output`, for what the generator refuses or warns about in a tool.
- `Catalog.toolFor` finds the definition of one tool as a caller sees it.
- `Operation.withResourceMetadata(url)` names the metadata of a protected resource in the challenges of an operation.
- The comparison of two documents reports `tool-removed`, `tool-added`, `tool-renamed`, `tool-address-changed`,
  `tool-effects-changed`, `tool-argument-hidden`, `tool-argument-opened` and `tool-argument-changed`.

### Changed

- **kapi builds on knot 4.1.0**, which `kapi-mcp-client-process` starts programs with.
- Cookies follow RFC 10025, the current standard for them. What kapi reads and writes stays the same.

### Security

- The build tool `ws` for the Wasm tests is raised to 8.23.4, which fixes four vulnerabilities of high severity. No
  published artifact contains it.

## 2.2.0 - 2026-12-29

### Added

- **The artifact `Document`**, off by default and `document = true` in the `artifacts` block of the Gradle plugin: the
  generated server then carries the document it was generated from, as `Routes.document`. It is one self-contained
  document of the generated operations, without `servers`, `webhooks`, `links`, extensions, comments and the addresses
  of files. Such a server needs `kapi-runtime-server` 2.2.0. Without the artifact the output is unchanged.
- `ApiDocument.reducedTo(operations)` returns that document with the operations one listener mounts and the components,
  security schemes and tags they lead to, for an application that serves its own description.
- `codegen.document.unsupported`, for a document the server cannot carry faithfully, such as one with `$dynamicRef`.
- `limits { operation(name) { … } }` gives one operation limits of its own, such as a larger upload, without raising
  those of all others; `ServerLimits.operations` and `ServerLimits.of` read them.
- `ClientEvent.Rejected` and `ClientEvent.StreamEnded` on the topic of a client: a call its protection refused and a
  stream that ended before its last event. Until now only the logger was told. A `when` over `ClientEvent` without an
  `else` needs both.

### Changed

- **kapi builds on Kore 3.5.0, konfetti 2.1.2, kollect 3.1.0, kontinuity 3.1.0, Konnect 2.3.0, kaml 1.3.0, kxml 1.1.1,
  krypt 2.1.1, kompress 1.0.2, Ktor 3.6.3, KotlinPoet 2.5.0, Kreate 5.12.2 and the pipeline of kotlin-workflow 2.2.0.**
- A build of main and a release no longer wait for a macOS runner, and every target is published from Linux. develop
  still tests on macOS when a runner is free.

### Fixed

- **`kapi-bom` manages the `-jvm` artifact of every multiplatform module**, such as
  `com.davils:kapi-runtime-client-jvm`, so a Maven build that imports it needs no version of its own for them.

## 2.1.0 - 2026-12-25

### Added

- `Input.body` and `Input.bytes` with a `rule` for what no value checks by itself, and `Input.checked` for a field of a
  form that was read already.
- `MessageCodec.rule`, the rules a message a channel receives must keep. A message that breaks them, or that reports
  violations of its own as `Validatable`, closes the channel with 1007 like one that cannot be read.
- `ApiClient.decode` with a `rule`, and `ValidationScope.eachItem` and `ValidationScope.eachEntry`, which report under
  the index or the key of an element.
- `ServerCodes.INCOMPLETE`, the code `kapi.server.incomplete` of a 400 problem for a body that ended before all of it
  arrived.
- `ClosedSerializer`, `ValidationScope.unknownProperties` and `ConstraintViolationCodes.ADDITIONAL_PROPERTIES` for
  objects that refuse what they do not know, and `Input.parts` with a `rule` over all parts.
- `codecs { }` in `ServerSettingsBuilder`, `ClientSettingsBuilder` and `MockApiBuilder`, `credentials { }` in
  `ClientSettingsBuilder` and `formLimits { }` in `CodecsBuilder`. Imports of the functions with the same names may be
  unused afterwards.
- `AsyncApi.compare` compares the reply of an operation, against the direction of the operation: `reply-removed`,
  `reply-added`, `reply-channel-changed` and `reply-address-changed`.
- New codes: `channel-parameter-changed`, `channel-server-removed`, `channel-server-added`, `server-variable-changed`,
  `message-correlation-changed` and `dependent-required`.
- `OpenApi.compare` compares webhooks and callbacks as requests the provider sends: `webhook-removed`, `webhook-added`,
  `callback-removed` and `callback-added`.
- New codes: `dependent-required`, `server-variable-changed`, `parameter-empty-value` and `response-header-added`,
  `-required`, `-optional`, `-serialization` and `-deprecated`.
- `ParameterFormat.readRawPath` and `readRawEntries` read parameters that are not decoded yet, and `entriesOrNull` and
  `cookieEntriesOrNull` refuse what a style cannot carry.
- `contractCheck` splits parameters like the server and decodes cookies.
- `CallBuilder.isIdempotent` declares whether a call may be repeated, before what its method says.
- `ReplyBuilder.itemEvents` and `ApiClient.itemEvents` stream whole events as objects with the fields `data`, `event`,
  `id` and `retry`.
- **`ServerCodes.UNAVAILABLE`**, the code `kapi.server.unavailable` of a request whose credentials could not be checked.
- `Document.resolve(item)` returns a path item together with what its `$ref` leads to.
- `openapi.path.reference-conflict`, a warning for a field that a path item declares both beside its reference and in
  the target of it, which OpenAPI leaves open. What stands beside the reference applies.
- `RedirectPolicyBuilder.crossOriginHeaders` and `RedirectPolicy.crossOriginHeaders`.
- **`OAuthTokens.grantedScopes()`** returns the scopes the server granted.
- **`ReplayGuard.release`**, which gives a signature back. The guard of `ReplayGuard.inMemory` implements it. **A guard
  of your own** keeps its old behaviour, a retry after a failure is a replay, until it implements `release`. The bytes
  it receives are now always 32 long, and signatures it stored before the update are not recognized.
- **The diagnostic `codegen.security.role-unenforced`**, a warning for a role demanded of a scheme of type `apiKey`. An
  API key carries no roles, so the server does not enforce it and the operation has to check the caller.
- `SchemaLimits.maximumPatternStates`, 1,000,000 by default, bounds the states of all patterns of a schema together,
  and `SchemaLimits.maximumUriCharacters`, 67,108,864 by default, bounds the characters its identifiers and references
  resolve to, so that a long `$id` cannot be multiplied by its subschemas.
- `asyncapi.schema.format-mixed`, a warning for a schema without a `schemaFormat` of its own that is referenced as a
  schema of OpenAPI 3.0 and as one of AsyncAPI or JSON Schema. It is read in the first of these formats.
- `CallFailure.ChannelSettingRefused`, which names a setting of the `WebSockets` plugin that an engine refuses, and
  `CallFailure.ChannelQueuesUnbounded` for a plugin whose queues are unlimited. A `when` over `CallFailure` without an
  `else` needs a branch for each.
- `ShownText` shows a value that may hold text of a peer; generated code uses it in `toString`.
- **`Request.principals`**, the principals of a request by the names of their schemes. `Request.principal` and
  `currentPrincipal()` stay the one of the scheme the document names first.
- **`ServerSettings.allowedOrigins`** and `ServerViolationCodes.ORIGIN_INVALID`.
- `DiagnosticCodes.adjustable` of `kapi-spec-openapi` and `kapi-spec-asyncapi` lists the codes a severity policy may
  downgrade.
- The generated server can set every header a response declares. A header that is an enumeration, a date, a list, an
  object or sensitive was missing in the response class without a diagnostic, even when it was required; it is now a
  text as it stands on the wire. A service that answers with a response that requires such a header has to name it after
  the code is generated again.
- The documentation of a generated function names the `default` of each parameter that is `null` when it is left out.
- The generator reports what it leaves out: each media type of a body or a response it does not implement with
  `codegen.media-type.omitted`, `additionalProperties` that is true next to `properties` with `codegen.schema.omitted`,
  `allowEmptyValue` of a parameter that is no text with `codegen.parameter.empty-value`, and `servers` of a path or an
  operation, which the generated client does not call, with `codegen.operation.server`.
- `OpenApi.write` and `AsyncApi.write` take a `maximumOutputLength`. Both write documents of up to
  `YamlLimits.HARD_DEPTH` levels, where `write` stopped at 256 before, and document the exceptions they throw.
- `SecurityRequirement.references` holds the security schemes that a requirement of OpenAPI 3.2 names by their URI. Such
  a requirement was refused with `openapi.security.unknown-scheme`; it is resolved, generated and compared now, under
  the name of the component where the URI leads to one.
- `openapi.path.character` reports a path whose text holds `?`, `#`, white space or a control character. The code is an
  error and may be downgraded.
- `openapi.reference.base` warns about a relative reference in a schema with an `$id` that JSON Schema resolves to
  another target.
- `kapi-runtime-core`: `ServerSentEventReader.announcedEventId` tells a stream that named no event ID from one that
  reset it.

### Changed

- A regenerated client reports an answer that breaks the rules of its schema as `Malformed`, whose reason names the
  paths and the codes and never a value. An enum value the client does not know stays readable.
- The sealed messages of a generated channel are `Validatable`.
- A document whose rules the generator dropped before can lead to new warnings, and one with shared properties next to a
  choice to an error. Repeat the shared properties in every member of the choice to generate it.
- A comparison that passed before may fail now, because it sees more. `acknowledge` accepts a code that is known.
- An `itemSchema` of a `text/event-stream` that is no object with the property `data`, names a property an event does
  not have, or gives a field another type than the event has, is refused with `codegen.operation.unsupported`. Describe
  the content of `data` with `schema` instead. Code generated by 2.0.3 keeps running and has to be generated anew to
  change what it sends.
- The warning about a keyword beside a `$ref` in a schema of OpenAPI 3.0 names the notation that works: beside `allOf`
  with the reference as its only member.
- The type of a nested object in a generated patch is its patch shape, such as `Patch<AddressPatch>` instead of
  `Patch<Address>`, and the values of a map in it may be null. Code that builds or reads such a patch has to follow once
  it is generated anew.
- A choice between several schemas and a model of another document inside a patch are refused with
  `codegen.operation.unsupported`, because they have no patch shape. `dependentRequired` of a patch is reported with
  `codegen.schema.unchecked`.
- A path item whose `$ref` leads back to itself, or passes through more references than `maximumReferenceHops`, is now
  an error of the reading, as for every other reference: `openapi.reference.cycle` and
  `openapi.reference.chain-too-long`.
- `Operation` and `ChannelEndpoint` refuse a template with two parameters without a text between them, such as `{a}{b}`,
  and one with an empty segment in the middle. The generator refuses such a path for a server with
  `codegen.operation.unsupported`. Neither worked before.
- A document that was read with a warning may be refused now, for a mistake the warning hid. What a severity policy
  accepts stays accepted at exactly its place, and what is beside it is checked.
- `openapi.component.name` names the component instead of the object that holds all of them.
- Servers of one channel that demand different security are refused with `codegen.asyncapi.security.mixed` even when
  the operation has security of its own.
- **A registered or loaded schema without `$schema` is read in `defaultDialect`,** as the documentation says, and no
  longer in the dialect of the schema that refers to it first. Keywords such as `dependentRequired` and `prefixItems`
  had no effect in a file that a draft-07 schema referred to. Draft-07 files that rely on `dependencies` need their own
  `$schema` or a matching `defaultDialect` now.
- The key of a channel, an operation or a message with other characters than letters, digits, dots, hyphens and
  underscores, such as `user/signedup`, is the warning `asyncapi.key.naming` instead of the error
  `asyncapi.key.invalid`: AsyncAPI gives these keys no pattern. The generator asks to acknowledge it.
- A reading of AsyncAPI no longer reports `asyncapi.operation.key-duplicate` and
  `asyncapi.security.reference-placement`, which AsyncAPI allows. The generator still refuses a security scheme that is
  no component of `components/securitySchemes`.
- The Gradle plugin accepts an error of the reader that a severity policy may downgrade, such as
  `asyncapi.structure.schema`, once `acknowledge` names its code with a reason.
- `Document.effective` of AsyncAPI merges the headers, bindings, correlation id, external documentation and extensions
  of traits field by field, as AsyncAPI asks for. It took each of them as a whole, so that headers of a message hid
  those of its traits, also from `AsyncApi.compare`.
- The channel of a reply of a root operation has to be one of the root `channels`; another one is reported as
  `asyncapi.operation.channel-placement`.
- A header or cookie parameter whose name is no token of HTTP is refused with `codegen.operation.unsupported`. No call
  could ever send it.
- `FilePart.headers` is deprecated: `multipart/form-data` knows no other header fields, so the client never sent them
  and the server never read them.
- **Only `nullable`, `readOnly`, `writeOnly`, `x-kapi-sensitive` and `x-kapi-ignore` apply beside a `$ref` in OpenAPI
  3.0.** The reader reported every field there as ignored and took it over all the same. The message says now which
  fields apply anyway, and the others, such as `description`, `x-kapi-name` and `x-kapi-type`, have no effect anymore;
  hold the reference in `allOf: [{$ref: ...}]` beside them to keep them.
- The reader refuses the merge key `<<` in every table of names, such as `properties`, `headers` and `responses`, and in
  the schemas of AsyncAPI, unless `hasMergeKeys` is set. It was read as a name before. A quoted `"<<"` stays a name.
- A discriminator whose mapping points at nothing in its document is an error, also outside of `#/components/schemas/`.
- `kapi-runtime-server`: the bulkheads and rate limiters of an operation carry its name in lower-case words, such as
  `kapi-server-operations.list-pets` for `listPets` instead of `kapi-server-operations`. The operations of a server no
  longer overwrite each other's readings. An operation whose name cannot be written that way keeps the old name.
  Dashboards and alerts that select these names need the new ones.
- `kapi-runtime-client`: the default retry, protection and circuit breaker carry the name of their client, such as
  `kapi-client-breaker.api` instead of `kapi-client-breaker`, and so does the retry of an event stream. Clients that
  share a meter registry no longer overwrite each other's readings. Dashboards and alerts that select these names need
  the new ones.

### Fixed

- **A closing channel loses no message.** The client cut the connection right after its block, so messages `send` had
  taken never arrived while the outcome said 1000. It now writes them, closes and waits up to
  `ChannelSettings.closeTimeout` for the answer of the peer. The outcome is 1000 only when the peer confirmed, 1006 when
  it did not, and the code of the peer when it refused with one. After `close()` the last messages of the peer still
  arrive, and a block that fails closes the channel with 1011. The Java engine of Ktor hides the answer of the peer and
  reads nothing after its own close, so 1000 there means that everything was written.
- **Opening a channel is a call like any other.** The handshake went past the interceptors, the protection and the
  telemetry of the client. It now passes every phase, is counted, timed and traced, and an interceptor that fails keeps
  the channel closed. A redirect of a handshake is not followed.
- **A channel and a streamed upload recover from a 401.** A handshake answered with 401 refreshes the source of its
  credentials, or takes the DPoP nonce it was given, and is sent once more. An upload that streams is not sent again,
  but its source refreshes, so the next call carries a new token.
- **A `$ref` to a nullable object, enum or union accepts `null`.** Required properties, list items and map values behind
  such a reference refused a valid `null` on the server and made an answer `Malformed` on the client, in OpenAPI 3.0
  and 3.1. Their type is nullable in regenerated code.
- **`HEAD`, 204, 206 and 304 work with `contentCodings`.** The client decoded every answer that named a coding, so an
  answer without content ended as `Encoding(gzip, Truncated)`, and a part of a file as `Corrupt`, their status and
  headers lost. An answer without content is left alone now, a 206 is handed out as it came, and a call with a `Range`
  asks for `identity` unless it names its own `Accept-Encoding`.
- `AsyncApi.compare` reads an operation that names no messages as one that carries all messages of its channel, as the
  generator does. Changes of these messages went unnoticed, and writing them out was a change.
- A `payload` or `headers` on one side only are compared with a schema that accepts everything.
- The messages of a channel no operation uses are compared, for both directions.
- An operation that moves between two channels without an address is reported.
- A tuple under `items`, `not`, `if`, `patternProperties`, `contains`, `dependencies` and `propertyNames` are no longer
  ignored, and of an inclusive and an exclusive bound the tighter one counts.
- A reference that leads nowhere is reported as `incomplete`.
- `OpenApi.compare`, `AsyncApi.compare` and with them `kapiCompatibility<Name>` report the changes of schemas they
  passed over or blamed on the wrong side:
  - A keyword or a schema that is missing accepts everything. `additionalProperties`, the schema of a media type and of
    a header are compared with it when only one version has them.
  - A schema that becomes a `oneOf` or an `anyOf`, or stops being one, is judged by the values it accepts, so a free
    object that becomes a choice breaks the clients that send it.
  - A name that leaves `required` without being declared, `dependentRequired`, and a property that becomes visible or
    hidden through `readOnly` or `writeOnly`.
  - The schemas a `discriminator` tells apart, also those that extend the base through `allOf`, and the values of its
    `mapping`.
  - Keywords without a judgement, such as `not`, `if`, `prefixItems`, `patternProperties` and `xml`, are reported as
    `incomplete`, or break both sides when a schema inside them changes.
  - A required property, parameter or body that is removed from a request breaks providers as well.
  - Schemas at places longer than 256 characters are no longer taken for one another.
- Two spellings of one schema are no longer a change: a `$ref` and an `allOf` of that reference alone,
  `type: [string, 'null']` and an `anyOf` of both, `multipleOf: 1` and `1.0`, a minimum of zero for a length, and the
  default `style` and `explode` of a parameter.
- `OpenApi.compare` also reports the `itemSchema` and the `encoding` of a media type, headers of a response that are
  added, required, optional, deprecated or serialized differently, `allowReserved` and `allowEmptyValue`, the variables
  of a server, the servers of a path or an operation, and a reference that leads nowhere.
- **A request of the other side is no longer taken for a reply.** Both sides of an AsyncAPI channel choose their
  correlation ids on their own, so a request of the server could complete a request of the client with the same id, and
  the other way round. The generated correlation gives an id only to the messages the document declares as `reply`;
  every other message reaches `incoming` or `receive`. Generate the code again to get the fix. A hand-written
  `Correlation` does the same when its `received` returns `null` for a message that is no reply.
- **`AdmissionPermit.complete` gives the time of the handler alone.** A generated handler reads the body itself, so the
  time a slow client took to send it counted as time of the handler, and a few slow clients could make an adaptive limit
  refuse everybody else. The time the server waited for the body is now left out, as the documentation says, and is zero
  for a request the handler answered with `Input.refused`.
- **List headers count with all of their lines.** The client read `Link`, `RateLimit`, `WWW-Authenticate` and
  `Content-Encoding` by their first line only. `linkPages` ended after the first page without an error when a server or
  a proxy put `rel="next"` into a later line, the retry disregarded a spent quota, and a call bound to a DPoP key
  missed the demand for a nonce. Several lines are read like one line with commas now, and the nonce is recognised by
  the `error` parameter of the DPoP challenge instead of by a piece of text.
- **`request.authority` is filled over HTTP/2.** It was read from `Host` alone, which an HTTP/2 request replaces by
  `:authority`, so it was empty and every signature over `@target-uri` or `@authority`, as the default policy of
  webhooks demands, ended with 401. Without a `Host` the server takes the `:authority` as it was sent on Netty. On
  another engine it reads the host and the port that Ktor tells, which is the port of the server if the `:authority`
  named none.
- **`x-kapi-idempotent: false` keeps a call from being repeated.** The runtime knew only a mark for `true`, so a
  generated client sent a `GET`, a `PUT` or a `DELETE` marked with `false` up to three times. The mark wins over the
  method now. An `Idempotency-Key` and an answer that `unserved` accepts still allow a repetition. Clients have to be
  generated again.
- **`itemSchema` of a `text/event-stream` describes the whole event, as OpenAPI 3.2 defines it.** Generated servers
  wrote the item as JSON into `data`, and generated clients expected it there, so neither worked with another peer. Now
  `event`, `id`, `retry` and `data` of the item are the fields of the event on the wire. A `schema` without an
  `itemSchema` still describes the content of `data`, so documents of OpenAPI 3.1 behave as before.
- **A new signing key works at once.** `KeySource.cached` kept its keys to the end of their lifetime although a token
  named a `kid` that was not among them, so the tokens of an authorization server that changed its key were refused
  until then. `JwtAuthorizer` now asks for the keys of an unknown `kid` with the new `KeySource.keysFor`, and `cached`
  fetches them again, at most once in 30 seconds.
- **Media ranges and lists of media types work in generated clients and servers.** A body, a response or an `encoding`
  may name a range such as `image/*` or a list such as `image/png, image/jpeg`. The generated server took only
  `application/octet-stream` for such a body and answered every other upload with 415, a response was written with the
  range itself as its `Content-Type`, which failed, and a list in `encoding.contentType` failed as soon as the part was
  written. Now the server takes every media type the range holds and hands the type of a raw body to the service as
  `mediaType`, and a response under a range has a `mediaType` that the service names. The function of the client takes a
  `mediaType` as well, which is optional where `application/octet-stream`, `application/json` or `application/xml` lies
  in the range. A part takes the first media type of a list that fits it, and a file under a range keeps the type it
  names itself.
- **What has no media type to write is refused.** An optional body under a range that no usual type stands for, a query
  string under a range, server-sent events under a range that does not hold them and a content type of a part that
  cannot be read end the generation with `codegen.operation.unsupported`.
- **The generated API follows the ranges.** The functions of the client, the methods of the service and the responses
  change for operations whose document declares a range. Everything else is generated as before.
- **A stream that fails on Netty no longer looks like a whole one.** When the producer of a stream failed after its
  first records, kapi cancelled the response and left it to the engine to break the connection off. Netty mostly sent
  the last chunk instead, so a client read a cut export as a complete one. The server now closes the connection itself
  on Netty, and resets the stream over HTTP/2, before the response can end, for `stream`, `lines` and `events` and in
  generated servers.
- **Optional security knows its caller in either order.** With `security: [{}, {bearerAuth: []}]` the server let every
  caller in as anonymous without looking at the token, and the client sent none. The empty alternative now counts last
  wherever the document lists it, in the server and in `Credentials.choose`. A client whose token source has no token
  still calls such an operation without one when the empty alternative is listed first.
- **An outage of the authentication is no longer answered like a wrong credential.** When an `Authorizer`, a
  `KeySource`, an `IntrospectionTransport`, a `DeliveryVerifier`, a `SignatureKeyResolver` or a `ReplayGuard` failed,
  the server answered 401, so clients threw valid tokens away and senders gave webhooks up, and optional security went
  on with an anonymous caller. Nobody reported it either. The server now tries the other alternatives that have schemes,
  answers 503 with a `Retry-After` when none grants, logs the type of the failure and publishes `ServerEvent.Failed`.
  **An authorizer or a verifier that throws to refuse** a credential has to return `Authorization.Denied` or
  `Verdict.Refused` instead. `MessageSignatureVerifier` and `IntrospectionAuthorizer` throw themselves when what they
  ask fails, the latter also for an answer that is `null` or no JSON object.
- **A merge patch tells an absent property from a null one at every level.** `x-kapi-tri-state` reached only the
  properties of the body itself: `{"address":{"city":"Köln"}}` and `{"address":{"street":null,"city":"Köln"}}` arrived
  at the service as the same value, so it either deleted what the caller had not named or could delete nothing. The
  objects nested in the body now have a patch shape of their own, also as values of `additionalProperties`, where an
  entry of `null` is one to remove. Lists are replaced as a whole, as RFC 7396 says.
- **Operations behind the `$ref` of a path item are generated, checked and compared.** The generator read only what
  stood on the path item itself, so clients, services, routes, senders, receivers and mocks missed the operations of
  every path, webhook and callback behind a reference, without a diagnostic. They are now the same as for a document
  that writes them inline, through several references, in the same document and in another file. The rules for path
  parameters and for `querystring` follow the reference as well, and so does the contract check of
  `kapi-runtime-testing`, which followed one reference only.
- `OpenApi.compare` follows every reference of a path item, not only the first, and compares what stands beside it. A
  removed operation behind two references or beside one was not reported.
- **A partial grant no longer leaves a client without tokens.** Every refresh asked for the configured `scopes`, also
  for those the server had not granted, and the source repeated a request refused with `invalid_scope` for good. A
  refresh now names no scope, or with a `Grant.RefreshToken` of the settings only what was granted, and the source
  starts again with its configured grant after every final refusal of a refresh token, not only after `invalid_grant`.
- **A delivery that was not processed can be sent again.** With a `ReplayGuard`, a delivery answered with 429 or a
  status from 500, one whose handler failed and one that was cancelled had used up its signature, so every retry of the
  same request was refused with 401. The server now gives the signature back; while a delivery is processed it stays in
  use, so two at the same time still reach the handler once.
- **A request of the server that times out loses no message.** A message that arrived at the moment of the timeout
  disappeared. The next `receive` gets it, in order, and a late reply as well.
- **A required property that is `null` is written.** The default JSON left out every `null`, so requests and responses
  lacked properties the document requires, and strict peers and the contract check refused them. A required property is
  always written now, an optional one is left out when it is `null`, in JSON, CBOR and YAML. **This changes the
  default**: the default JSON no longer writes other default values either, which generated models do not have; a model
  you wrote yourself and send through kapi keeps them with `@EncodeDefault`, or with a `Json` of your own in
  `codecs { }`. Problems the server answers with are written as before.
- A missing required property that may be `null` still counts as `null` by default, because clients and servers of kapi
  up to 2.0.3 leave it out. Set `json = Json { ignoreUnknownKeys = true }` in `codecs { }` as soon as every peer writes
  it: a server then answers with 400 and a client reports the answer as malformed. The KDoc of `CodecsBuilder.json`
  names what a `Json` of your own changes.
- **An optional property refuses `null` where its schema does.** It was read as if it were missing. Generated models
  mark such a property with the new `@NeverNull`, and JSON, CBOR and YAML refuse it: a server answers with 400, and a
  client reports the answer as malformed. A model generated before, or written by hand, reads `null` as before.
- **The members of a union are read as strictly as every other object.** The text `"5"` passed for a number inside of
  them. Generated unions extend the new `UnionSerializer`.
- `nullable: true` next to `allOf` with one reference makes that type nullable; the generator wrote a copy of an object
  and refused an enum.
- **The target of a `$ref` in a schema of AsyncAPI is read in the format of the schema that refers to it.** A schema
  with a `schemaFormat` of OpenAPI 3.0 lost that format behind a reference, so `nullable: true` was dropped without a
  diagnostic, a generated server closed the connection when a valid message held `null`, `exclusiveMinimum: true` was
  refused, and a comparison did not see that `nullable` was gone.
- **Live streams arrive as they are sent with `contentCodings`.** The client asked for its content codings for streams
  too, but kompress hands out decoded content only after 4 MiB of coded bytes or at the end, so the events of a server
  that accepted arrived all at once or not at all. `bytes`, `lines`, `records` and `events` ask for `identity` now
  unless the call names its own `Accept-Encoding`. The KDoc of `contentCodings` and `CodingEncoder.decode` says when
  a stream that is coded all the same is handed out.
- Reading Swagger 2.0 translates headers, properties, definitions, shared parameters, shared responses and security
  schemes whose name starts with `x-`. The upgrade took such a name for an extension and left the entry in its old form,
  so that a response header `x-next` made a valid document invalid and a property with `x-nullable` lost its `null`.
  Among paths and the responses of an operation, `x-` still marks an extension.
- **CIO no longer ends streams and long calls after 15 seconds.** Without `connect` or `socket` the engine applied its
  own `requestTimeout`, also to streams and to calls with a longer `Timeout.request`. Streams and calls with a
  `Timeout.request` turn it off now; a call without any time is still left to the engine.
- **An unsigned 64-bit number keeps its value in XML, YAML and CBOR.** From 2^63 on, XML wrote a negative number, CBOR
  wrote the nearest `Double` and YAML failed, and all three refused the right number, although JSON carried it exactly.
  All codecs read and write the whole range of `ULong` now, and all refuse `-1`. CBOR refuses to write an integer beyond
  64 bits that it would have to round, and YAML keeps every digit of a number in a free-form field.
- **Channels open on `wasmJs`.** The JavaScript engine of Ktor refuses a frame limit and pings of its own, so every
  channel failed there with an exception. The client leaves both to the engine, checks `maxMessageBytes` itself and
  closes with 1009 beyond it.
- The check against the official schema of AsyncAPI no longer refuses the bindings `mqtt5`, `mercure`, `pulsar` and
  `ibmmq` and the extensions of message examples and OAuth flows, which the specification allows.
- A `$ref` inside an extension of an AsyncAPI schema is no longer resolved as a reference to a schema.
- A media type of AsyncAPI may hold semicolons and escaped quotes inside a quoted parameter.
- **Rules for `float` and `uint64` decide exactly at the limit.** Generated code compares a `Float` and a `ULong` with a
  literal of their own type instead of a `Double`, and checks `multipleOf` of a `Float` by its decimal text, so
  `maximum: 0.1` accepts `0.1`, `multipleOf: 0.1` accepts `0.3`, `const: 1.1` accepts `1.1`, and
  `maximum: 18446744073709551614` refuses the next number. Generate the code again to get the check.
- **A pattern with a code point that does not exist is refused.** `\u{80000000}` and larger values overflowed and were
  accepted, and a class that began with one matched characters nobody named.
- **`maxDepth` above 400 has an effect for JSON.** JSON was refused from 401 levels on, whatever the setting, while CBOR
  followed it. Both follow it up to `Codecs.HARD_DEPTH` now.
- **A deeply nested typed value no longer ends a native process on Windows and Apple.** With a `maxDepth` far above the
  default of 64, content for a type that contains itself could exhaust the small stack of a thread there. On these
  targets a typed value nests at most 64 levels now, and deeper content is refused. Free-form values outside a union
  still follow `maxDepth`, and the JVM, WebAssembly and Linux keep the full depth.
- **An integer may be written with a fraction of zeros.** JSON such as `5.0` is read into an integer field, as JSON
  Schema 2020-12 defines, and `const: 1.0` accepts the value of the document.
- **Text and XML are written in the charset their `Content-Type` names.** The content was always UTF-8, so a receiver
  misread every umlaut of an answer sent as `text/plain; charset=iso-8859-1`. `Codec` has a new `encode` that is given
  the media type; the built-in codec of `text/plain` and the XML codec write `utf-8`, `us-ascii` and `iso-8859-1` and
  throw for any other charset or a character it cannot carry. A codec of the application keeps working unchanged.
- **The union of the schemas that extend another has all of them.** Schemas that extend the base through others were
  missing and answered with 400. The base itself and a schema of the chain with a discriminator of its own have no class
  in the union; the generator reports them with `codegen.schema.omitted`. `discriminator.defaultMapping` of OpenAPI 3.2
  is read: a value that names no member, or none, becomes the default.
- **A member of a union keeps the name of its schema as a value beside `discriminator.mapping`**, unless the mapping
  gives the name to another schema.
- **A form of `application/x-www-form-urlencoded` without any field is a form.** The generated server required the form
  even when the document did not, and `Input.body` took an empty form for a missing body, so a call without optional
  fields always ended with 400.
- **An array of objects in `multipart/form-data` is one part per element**, as OpenAPI 3.0.4, 3.1.1 and 3.2 describe,
  for the generated client and server. Both sides wrote and read one part with the whole array before, so generate both
  again together.
- **An optional list or list of files with `minItems` can be left out in `multipart/form-data`.** The service receives
  `null`, as with JSON.
- **More equal names are reported with `codegen.name.collision`** instead of failing at compilation or losing a file:
  the serializer of a union, `entries` among the names of an enumeration, an operation `toString` or `hashCode` without
  parameters, groups that differ only in case, two webhooks or callbacks with one path, and any two generated files
  whose paths differ only in case. A header `Items` of a streamed response becomes `itemsHeader`.
- **Two AsyncAPI channels with the same address are refused for a server** with `codegen.asyncapi.channel.address`,
  whatever their parameters are called. The generated server did not start or never reached the second one.
- **`x-kapi-timeout` of an operation keeps the parts of its path that it does not name.** An operation that set only
  `connect` lost the timeout of the whole request.
- **`x-kapi-ignore` leaves out a schema of the components.** A reference to such a schema is refused with
  `codegen.reference.unsupported`; a property with such a schema is left out as well.
- **`x-kapi-group` groups webhooks and callbacks**, which all became one sender and one receiver before.
- **A range for an `If-Range` with a date is only served if the date identifies the content.** An HTTP-date is accurate
  to the second, so a client could join parts of two versions of a file that changed twice within one. **This changes
  the default**: `Request.ranged` with only `lastModified` answers such a request with the whole content and 200. Set
  `RepresentationState(lastModified = …, isLastModifiedStrong = true)` if the content never changes twice within a
  second, or better give it an entity tag.
- **Text of a header parameter keeps the blanks around its commas.** Only the blanks around the whole value are dropped,
  and only lists and objects are split.
- **Characters outside the Basic Multilingual Plane, such as an emoji, stay as they are when a form, a query or a cookie
  carries them without percent-encoding.** They arrived as `??`.
- **A text cut in the middle of an emoji refuses the call.** Such a lone surrogate has no UTF-8 and was sent as `?` in a
  path, a query, a cookie, a form and a part of a form; the call is refused with `PathRefused` or `ParameterRefused`
  now.
- **One link no longer makes a whole `Link` field unreadable.** The target of a link may be empty, and a parameter with
  text outside ASCII, such as an umlaut in `title`, is left out while its link is kept, so `linkPages` goes on.
- **`Links.find` and `linkPages` skip a link with an `anchor`**, which describes another resource.
- **Backslashes in the names of fields and files of a form are kept.** `Content-Disposition` is read with the backslash
  as an escape only before a quote and another backslash, and a name may end in one.
- **The end of an empty content is answered with 200 instead of 416**, as `RangeResolution.Full`.
- `ContentRange.parseOrNull` compares the unit without case, so an answer with `Content-Range: Bytes 2-3/9` is read.
- **A document in the folder of the project builds.** The build directories of projects and the folders `.gradle` and
  `.kotlin` below `root` are no inputs of the tasks any more; they let `build` fail with an undeclared dependency and
  kept the generation from being up to date. A document that references files of a build directory needs a `root`
  inside it. The example of the README applies the serialization plugin and keeps its baseline inside `root`.
- **The locations of the SARIF log are found by code scanning.** They start at the root project instead of the `root`
  of the document, and every segment of a path is percent-encoded. The JSON report keeps the path relative to `root`.
- **The provenance names the digest the document has.** Other line endings run the tasks again; Gradle took them for the
  same document before, and the provenance kept the digest of the old bytes. Check out documents with the same line
  endings everywhere, such as with `*.yaml text eol=lf` in `.gitattributes`, to share a build cache.
- **The provenance and the SARIF log name the version of the generator that ran**, which it reads from its own
  manifest, also when the build sets `generatorClasspath`. A generator without a manifest is called `development` there.
- **A short outage of the token endpoint no longer discards a valid token.** When a renewal fails, or takes longer than
  a second, `OAuthTokens` hands out the old token until it expires and pauses between its attempts.
- **`leeway` is at most half of the lifetime of a token.** A token that lived no longer than the leeway was fetched anew
  for every call.
- **`expires_in` with decimal places is read**, such as `3600.0`, and rounded down. A value that cannot be read counts
  as one minute instead of no limit.
- **The device flow outlives a short outage.** It keeps polling at a longer interval after a broken connection, a
  timeout, a 429 or a status of 500 and above, until its time is up.
- **Opening a channel heeds the time limits of the call and the client**, and `ChannelSettings.handshakeTimeout`, 30
  seconds by default, when neither is set; `closeTimeout` limits only the close.
- **`ChannelClose.isLocal` is right** for every channel the client closes, also for a message too large and a missing
  pong.
- The generator refuses a path the server cannot route, such as `/files/*` or `/files/{größe}`, with
  `codegen.operation.unsupported`. The routes compiled before and threw when they were created.
- The generator resolves the mapping of a discriminator instead of taking its last segment for the name of a schema, so
  `other.yaml#/Cat` is no longer read as the `Cat` of the document.
- A reference that is only a fragment, such as `#/$defs/Item`, leads into the schema with an `$id` around it. It was
  refused as unresolved.
- `x-nullable` and the other forms of Swagger 2.0 apply in schemas that a Swagger 2.0 document keeps in files of their
  own, so `OpenApi.compare` reports `nullable-added` there too.
- **A reference below a keyword JSON Schema does not know finds registered documents.** A `$ref` in a schema of
  `components/schemas`, for instance, was unresolved if it led to a document registered with `schema` or known to the
  `SchemaLoader`, unless another schema referred to that document too.
- **`absoluteKeywordLocation` is a URI for every name.** Characters a fragment must not have, and `%`, are
  percent-encoded, so that a property such as `a b`, `{id}` or `a%41` is found again by a tool or a `$ref`.
- **`contractCheck` checks documents with any number of components.** From 64 schemas behind a reference on, every
  exchange was reported as `schema-invalid` and not checked, because each of them counted against `maximumDocuments`.
- `kapi-runtime-server`: `ContentDigestVerifier` and `MessageSignatureVerifier` check `Content-Digest` of a compressed
  delivery against the bytes that were transferred, as RFC 9530 defines it. A digest of the decoded content is still
  accepted.
- `kapi-runtime-server`: a channel reads messages up to `maxMessageBytes`. Ktor counts the frames of a message together
  against `maxFrameSize`, so the channel was closed with 1009 above `maxFrameBytes`, 64 KiB by default. A single frame
  may now be as large as a message.
- `kapi-runtime-server`: a `GET` operation and a channel can share a path. The channel takes the requests with
  `Upgrade: websocket`, the operation every other one; it answered 426 before.
- `kapi-runtime-server`: `JwtAuthorizer` and `IntrospectionAuthorizer` compare the scopes an operation demands with all
  scopes of a token. From 257 scopes on, a valid token was refused with 403 or 401. The principal still holds at most
  the first 256 scopes as roles.
- `kapi-runtime-server`: `Input.bytes` and `Input.parts` keep the limits of the server only, no longer the
  `maxContentBytes` of the codecs. A server whose `maxRequestBytes` is above `maxContentBytes` logs a warning when it is
  installed, since bodies that a codec reads stay within the lower limit.
- `kapi-runtime-server`: a form beyond `formLimits` is refused with 413 and `too-large` instead of 400 and `malformed`.
- `kapi-runtime-server`: every 401 carries `WWW-Authenticate`: `ApiKey realm="…"` for API keys, `ClientCertificate
  realm="…"` for mutual TLS and `Delivery realm="…"` for a webhook or callback that is not verified. Without the header,
  the `HttpClient` of the JDK threw an `IOException` instead of returning the answer.
- `kapi-runtime-server`: a query with a broken percent encoding, such as `?q=%zz` or `?q=100%`, is refused with the same
  problem detail as `?q=%ff` and logged. Ktor answered it with plain text before kapi saw it. Routes that are not
  mounted by kapi keep the answer of Ktor.
- **`%YAML 1.1` no longer changes how a document is read.** The directive switched the readers for OpenAPI and AsyncAPI
  to the schema of YAML 1.1, which applied merge keys although `hasMergeKeys` was off, and the YAML codec of the runtime
  also read `no`, `010`, `1:30` and `1_000` differently. All of them read the core schema of YAML 1.2 now, whatever
  version a document declares.
- **Keys with the same text are reported.** Of the keys `200` and `'200'` in one mapping only the last one counted, and
  outside the root document nothing said so. They are the error `openapi.source.key-duplicate` or
  `asyncapi.source.key-duplicate` (`DiagnosticCodes.SOURCE_KEY_DUPLICATE`) now, in every document and free value.
- **`contractCheck` reads parameters as a generated server does.** It uses the functions of the runtime, so a repeated
  single value, a list or an object that is not in the form of its style and a cookie that is no percent-encoded UTF-8
  are findings now, and header lists with blanks, percent-encoded cookies and a query string that is a form conform.
  The type of a parameter or a response header may also come from `allOf`, `anyOf`, `oneOf`, `enum` or `const`.
- **`contractCheck` honours `readOnly` and `writeOnly`.** A required property that is `readOnly` may be missing from a
  request, and one that is `writeOnly` from a response.
- **`contractCheck` reports every JSON body that is no JSON,** also if its media type has no schema, if it is no valid
  UTF-8 and for parameters with `content`.
- **`MockApi` records `Content-Length`** and the other headers a body brings along, such as `Content-Encoding`, as
  `RecordedRequest.headers` promises.
- `kapi-runtime-client`: a stream runs under the protection of its client. `lines`, `events`, `bytes` and the other
  streams went past the circuit breaker, so an open breaker held `execute` back while streams kept calling the failing
  server. A stream is judged by the head of its answer; `events` with a `Reconnection` treats a rejection like a broken
  connection.
- `kapi-runtime-client`: a call the client refuses itself, for want of a credential, a base URL or an allowed
  destination or by an interceptor, no longer counts as a success for the circuit breaker. It kept the breaker of a
  failing server closed, and closed one that was half open.
- `kapi-runtime-client`: a reconnection replaces a `Last-Event-ID` the call names itself instead of appending to it, and
  names none once the server reset the ID with an empty one.
- `kapi-runtime-client`: `.` and `..` are removed from the target of a redirect and of a `Link` header, as RFC 3986
  section 5.2.4 requires.
- `kapi-runtime-client`: a body JSON cannot hold, such as one with `NaN`, refuses the call with
  `CallFailure.ParameterRefused` for `body` instead of throwing out of the generated function.
- `kapi-runtime-client`: `CallBuilder.timeout` refuses a time that is not above zero, and a part of a millisecond is
  rounded up instead of down to none; the generator rounds `x-kapi-timeout` the same way. A call no request can be made
  of fails with `CallFailure.Unsent` instead of `CallFailure.Unreachable`, and does not count for the circuit breaker.
- `kapi-runtime-client`: a query parameter with `allowReserved` keeps its reserved characters and its percent-encoded
  octets, as `ParameterFormat` promises.
- **The metadata caches of several OAuth clients are told apart in events.** All were named `kapi-oauth-metadata`; the
  name now holds the client id and the issuer.
- `kapi-runtime-client`: a call that the credentials or an interceptor of a channel need, such as a sign-in with a
  client of its own, is sent as a call of its own and not as another handshake.

### Security

- **A body that never arrives no longer holds the place of its operation.** The server read the body of a request
  without a time limit while it held one of the `maxConcurrentRequests` of the operation, so callers that announced a
  body and did not send it could make the operation answer everybody else with 503, and an upload over HTTP/2 whose
  connection broke cost a place for good on Netty. A body may keep the server waiting for `ServerLimits.maxBodyStall`
  (20 seconds) and has to arrive with `ServerLimits.minBodyRate` (500 bytes per second) once it used that up; every
  second at that rate gives one second back. A body that stalls or stays slower is answered with 408 and the code
  `kapi.server.too-slow` (`ServerCodes.TOO_SLOW`), a streamed `Upload` or `MultipartUpload` throws
  `BodyRefusedException`, and the place is free again. An upload that keeps the rate may take as long as it needs, and
  the time a handler takes for what arrived never counts. When Ktor reports that the client left, a server that waits
  for its body notices within a second, over HTTP/2 as well. **This changes the default**: a client slower than that
  needs larger limits in `limits { }`.
- **The rules of a body hold for every form of a body.** A generated server checked only a body that is a model by
  itself. Lists, maps, plain values, enums and unions, the lists and files of a form, `text/plain` and binary bodies
  and the messages of a WebSocket channel reached the service unchecked, whatever `maxItems`, `pattern`, `enum` or the
  rules of the listed models said, and no diagnostic told. All of them are checked now, on servers and on receivers of
  webhooks and callbacks, and a violation names the item or the entry it is in, such as `body[3].name` or
  `body["a"].name`. What the generator cannot check of a body it reports as `codegen.schema.unchecked`. **Generate the
  code again to get the checks.** A test compares the generated server with the validator of `kapi-spec-schema`.
- **A client no longer chooses the codec of a form field, and no content builds an unbounded tree.** The `Content-Type`
  of a part of `multipart/form-data` chose the codec that read it, so a few megabytes of CBOR in a text field took
  hundreds of megabytes of memory. `Input.part` and `Input.partItems` read a part only as the media type the document
  names and answer any other with 400; overloads take several media types, which generated servers use for a field whose
  `encoding` names one. `ApiClient.decode` got an overload with the media types the operation declares, and generated
  clients answer any other `Content-Type` as `Malformed`.
- **JSON, CBOR, YAML and XML have a limit of values.** `CodecsBuilder.maxNodes` (250,000) bounds how many values, items
  and members one JSON or CBOR content may hold, the chunks of a CBOR string included, and the codec refuses content
  beyond it before the tree is complete. `maximumNodes` of the YAML codec and `maximumElements` of the XML codec are
  250,000 by default as well. **This changes the default**: an application that reads larger content sets these limits
  higher.
- **WebSocket channels hold back a fast peer and give up on a slow one.** Ktor queues the frames of a connection without
  a limit by default, so a peer that sent faster than the handler received, or read slower than it was sent to, filled
  the memory, against what the documentation of `ChannelSession` promises. `mount` and `ApiClient.channel` now refuse a
  `WebSockets` plugin whose queues are unlimited: set `channels { incoming = bounded(16); outgoing = bounded(16) }`
  next to `maxFrameSize`, on both sides, or an application with channels does not start. A send that the peer does not
  take gives up after the ping interval and the timeout together and cuts the connection, and so does a close.
- **A server limits its open channels.** `ChannelLimits.maxSessions`, 4,096 per endpoint by default, answers a further
  handshake with 503 and the code `kapi.server.overloaded`.
- **A handler ends after its client left.** One that waited for something else than its client ran on for as long as
  that took. It is cancelled `ChannelLimits.handlerGrace` after the channel ended, 15 seconds by default;
  `Duration.INFINITE` keeps the former behaviour.
- **Extensions unpack nothing past the limits.** `permessage-deflate` inflated a message before `maxMessageBytes`
  applied. A channel is not mounted on a plugin with extensions unless `ChannelLimits.isExtensionAllowed` is set, and
  the client refuses a server that agrees to one.
- **A body the connection cut never counts as whole.** Neither the server nor the client looked at how the channel of
  a body ended, so an upload or an answer that lost its connection reached the application as complete. Both compare
  what arrived with the declared `Content-Length`, before any content coding is decoded, and heed the failure the
  engine reports. The server answers such a body with 400 and a streamed `Upload` or `MultipartUpload` throws
  `BodyRefusedException`; the client ends the call with `CallFailure.Unreachable`, which its retry may repeat, and a
  stream never hands out its cut last item. The answers of an authorization server are read the same way, an upload
  from a `ByteReadChannel` whose source breaks fails the call, and `CodingEncoder` fails instead of coding the part of
  a broken source. The Netty engine of Ktor does not report a chunked request body that ends without its last chunk,
  so such a body still counts as whole there.
- **A reply keeps the place of its request until it is written.** `ServerLimits.maxConcurrentRequests` counted only the
  handlers that ran, so clients that read a large reply slowly, or not at all, held any number of replies in memory. A
  request now gives its place back once its reply is written or its connection ended, and a reply over 64 KiB is written
  in pieces and ends when the client reads nothing for `ServerLimits.maxStreamIdle`. A webhook or a callback takes its
  place before its body is read and verified.
- **The streams of an operation have a limit, and end once their client is gone.** The server ran any number of streams
  at once and learned that a client left only from the next write, so a quiet stream stayed for good after every
  ordinary disconnect, and on CIO its socket with it. An operation now streams at most
  `ServerLimits.maxConcurrentStreams` replies at once (4,096) and refuses the next with 503. A stream ends within a
  second once Ktor reports that the client left, and when nothing was written for `ServerLimits.maxStreamIdle`
  (5 minutes), whether the producer is quiet or the client reads nothing; its place and its `AdmissionPermit` are free
  then. Server-sent events send a heartbeat every 15 seconds, generated servers included; `ServerSettings.heartbeat`
  changes it, and `heartbeat = Duration.INFINITE` turns it off. **This changes the default**: a stream of records or
  bytes that is quiet for more than 5 minutes needs a larger `maxStreamIdle`, and `heartbeat = null` of
  `ReplyBuilder.events` now means the heartbeat of the server.
- **Requests on a channel no longer block it.** A cancelled request kept its place and its id, late replies filled
  `incoming`, and a request inside a collector of `incoming` waited for a reply that nobody read. A request frees its
  place however it ends, a late reply is dropped, and while a request waits the client reads on and holds up to
  `ChannelSettings.maxHeldMessages`, 256 by default, before it closes the channel with 1008.
- **A participant that leaves no longer ends the channels of others.** `ChannelSession.send` of the server threw a
  `CancellationException` or an `IOException` on a closed channel, which ended a handler that sent to many. It throws
  the documented `ClosedSendChannelException` however the channel ended, and a `CancellationException` only when its own
  caller is cancelled.
- **A header field sent in several lines keeps all of them on every engine.** On CIO, which also serves the native
  targets, only one line of a field was read: list parameters, `Accept`, `If-Match` and signatures lost values, and two
  different `Authorization` lines authenticated the caller with one of them instead of being refused with 401. On Netty,
  lines whose names differed in case were read twice. Every value is read once and in its order now, in requests, in the
  admission and in the handshakes of channels, and a credential in two lines is refused as ambiguous.
- **A closed object refuses a property it does not know.** `additionalProperties: false` had no effect in generated
  code: a server read `{"name":"x","admin":true}` and dropped `admin` in silence. It answers with 400 now and names the
  property, such as `body.admin`, at every depth, in the members of a union, in a form and in `multipart/form-data`.
  Beside `allOf` only the properties the schema lists itself are known, as JSON Schema demands. A generated client
  stays tolerant, so a server may add a property to its answers. A closed object read from XML is reported as
  `codegen.schema.unchecked`. **Generate the code again to get the check.**
- **No rule of a schema is dropped in silence.** `required`, `additionalProperties` and `dependentRequired` in a member
  of `allOf` and beside `$ref`, and limits, patterns and `const` beside `$ref`, `allOf` or a choice with `null` reach
  the generated check, for models, parameters, forms and the messages of a channel. Forms and `multipart/form-data`
  inherit fields and rules through `allOf` and `$ref` like JSON. Everything else that restricts a value is reported as
  `codegen.schema.unchecked` or refused as `codegen.schema.unsupported`, also `minProperties` of an object with
  properties, a required name that is no property and a limit that does not fit its type. A test walks through every
  keyword in every place.
- **What stands next to `oneOf` or `anyOf` is no longer lost.** Own `properties`, `required` and `allOf` next to a
  choice, and `anyOf` next to `oneOf`, left the model without these fields and their checks. The generator refuses them
  as `codegen.schema.unsupported` unless every member of the choice declares the same.
- **The handshake of a WebSocket channel is checked by its schema.** Patterns, lengths, limits, `multipleOf`, `const`
  and enums of numbers of query and header parameters lead to 400, as the KDoc of the routes promises.
- **A pattern, `enum` or `const` keeps its carriage returns.** One that held CR and LF as raw characters lost every CR
  in the generated code, so a pattern that forbids line breaks let a CR through.
- **`codecs { … }` in the settings of a client, a server and a mock takes effect.** The documentation showed this block,
  but it called the function that builds codecs and dropped its result, without a warning if `codecs` was imported:
  limits, a strict `Json` and codecs such as `xml()` were ignored. `credentials { … }` in the settings of a client and
  `formLimits { … }` in `codecs` were lost in the same way. All of them set what they build now, and
  `codecs = codecs { … }` still works. **This changes the default** of an application that has such a block: check the
  settings in it, because they apply from this version on. `resilience(name) { … }` of kontinuity must still be
  assigned, `resilience = resilience(name) { … }`.
- **A cookie of another application no longer fails a request.** The server decoded every cookie of the request to read
  one, so a foreign value such as `100%` was answered with 400. It decodes the cookies of the parameter alone now; a
  broken value of the parameter itself is still refused.
- **A delimiter inside a value no longer adds an entry to a list or a field to an object.** The client encodes every
  part of a list or an object on its own and writes the delimiter between them as it is, `ids=a%2Cb,c`, and the server
  splits the raw text of the path, the query and the cookie before it decodes the parts. Where a style has no way to
  tell the two apart, the client refuses the call with `ParameterRefused` or `PathRefused`: a pipe or a space in the
  pipe- and the space-delimited style, a comma in a header and in the raw `cookie` style, a dot in an exploded `label`,
  a bracket in the name of a field of a `deepObject`, and a blank at the edge of a header value. **This changes the
  default** for a query list or object with `explode: false`: a client of kapi 2.0 and a client that encodes the whole
  value send `ids=a%2Cb`, which the server now reads as one entry, as OpenAPI 3.2 asks for. Update the clients first;
  a server of kapi 2.0 reads what the new client sends as before.
- **A list with one empty entry stays one.** `ids=` in the query and in a cookie is a list with one empty entry instead
  of an empty list, which writes no parameter at all. The client refuses such a list in a header and in the path, but
  for the exploded `matrix` style.
- **A small document can no longer exhaust the memory or occupy a core after it was parsed.** The limits of a reading
  counted what the YAML parser reads, and nothing counted what the upgrade of Swagger 2.0, the references, the rules
  and the messages make of it, so a document of a few kilobytes whose parts multiply each other ended in an
  `OutOfMemoryError`. A reading now has one budget for all of that work, which grows with the length of its documents
  and with `maximumAliasExpansion` and with nothing else, and ends with `openapi.limit.nodes` or
  `asyncapi.limit.nodes` once it is spent. The upgrade refuses a document that would grow to more than four times its
  nodes plus `maximumAliasExpansion`, or past `maximumNodes`; the actions of all overlays share the budget; and a
  reading that is cancelled stops between its steps.
- The readers keep a place as a link instead of a copy of its whole path, read a target that several references lead
  to once, and compile every pattern once. The rules for paths, query strings, links and the messages of a channel
  compute what operations share once.
- The budget also counts what every path takes over from a path item it refers to and what every operation takes over
  from a shared `Content-Type` parameter of Swagger 2.0, so many small references to one large part end the reading with
  `openapi.limit.nodes`. The tags, examples and security requirements that messages and operations take over from a
  trait count as copied fields in `asyncapi.trait.too-large` and as steps of `AsyncApi.compare`.
- `OpenApi.compare` and `AsyncApi.compare` stop when `maximumNodes` steps are done, instead of computing on without
  reporting anything more than `incomplete`.
- A diagnostic holds at most 1024 characters of its message and says how long it was, instead of a megabyte of a key
  or a value.
- `AsyncApi.reader` evaluates `maximumPatternLength` and reports a pattern that is too long, is no regular expression
  or cannot be matched, as `OpenApi.reader` does. A document with such a pattern that was read so far is refused now;
  `asyncapi.schema.pattern-unsupported` is a warning.
- The KDoc of `ReadLimits` says how much heap a document near the default limits needs.
- **The generator is bounded like the readers.** A schema that many paths of `allOf` lead to is composed once, and the
  properties a document inherits may be at most 20,000 and four times the ones it declares; `allOf` through more than
  128 schemas, references through more than 32 others and types nested more than 128 deep are errors instead of a
  `StackOverflowError`. Operations of an AsyncAPI document that carry more than 100,000 messages between them are
  refused as `codegen.asyncapi.operation.messages`. A sample for a mock has at most 1,000 values and texts of 10,000
  characters; a property that demands more is reported as `codegen.sample.unavailable`. Looking up models, members of
  unions, channels and traits no longer grows with the square of the document.
- `tasks.withType<DocumentTask>().configureEach { maximumHeap = "2g" }` gives the generator more than its 512 MiB for a
  large document.
- **An encoded letter no longer leads past a fixed path to the operation with a parameter.** Next to `/users/{id}`, the
  request `GET /users/%72oot` reached the operation with the parameter instead of the one of `/users/root`, with the
  security of the former. The server matches paths itself now and compares fixed segments decoded, whatever else the
  application routes. An encoded slash or comma stays part of the value, and `Request.path` stays as it was sent.
- **A path value that is no percent-encoded UTF-8 is refused with 400** and named in the violations, such as `path.id`,
  instead of reaching the handler with replacement characters.
- **A token exchange never hands the token of one person to another.** `OAuthTokens` held one token and asked the
  subject only when that had expired, so a source shared by several users sent the token of the first one for all of
  them, and with a refresh token went on doing so. It now asks subject and actor before every use and holds the token
  and the refresh token of every pair apart, up to `OAuthSettingsBuilder.maxSubjects` pairs, 1,000 by default. Without a
  subject there is no token. `revoke()` revokes the tokens of the subject the caller has, and `grant` stays the token
  exchange.
- **`safeFilename` stays in its folder on Windows as well.** It kept a drive such as `C:application.yaml`, a data stream
  such as `report.txt:hidden`, the reserved names of devices such as `CON` and `nul.txt`, and a dot at the end. It takes
  the last segment after every colon too, removes dots and blanks at the end and is `null` for a device, the same on
  every platform and in `ContentDisposition` and `FilePart`. A handler must expect `null` for a file named `aux.c`. The
  client still sends the name of a file as it is, without its path.
- **A coded stream beyond its limit ends at once.** When a stream in a content coding of `contentCodings` broke the
  limit of its lines, records or events, the decoder went on, filled its buffer and waited for a reader that was gone.
  More than about 1 MiB of decoded content after the violation kept the call, its connection and its buffers until
  the application cancelled it, and a few kilobytes on the wire are enough for that. The client stops the decoder with
  the stream, so the call ends with the same failure as without a coding.
- **A handshake that is given up leaves no connection open.** A channel whose server answered too late, or whose caller
  was cancelled, kept its connection until the client was closed. It is closed at once. The new
  `ChannelSettings.handshakeTimeout`, 30 seconds by default, limits a handshake without a timeout of its own.
- **Names that collide no longer slow a server down on Native and Wasm.** The strings of these targets have no
  protected hash, so an object with thousands of chosen names took quadratic time. JSON and CBOR objects, the extensions
  of a problem and the maps of generated models are read into maps that compare names instead, and
  `CodecsBuilder.maxMembers` (10,000, at most 1,000,000) bounds the members of one object. Handwritten models get the
  same with `@Serializable(with = OrderedMapSerializer::class)` on a `Map`.
- **An answer that is no key set no longer locks every caller out.** `KeySource.jwks` read the error page of an
  authorization server as a set without keys, and `KeySource.cached` kept it, so every valid token was refused for the
  rest of the lifetime, 5 minutes by default. Text that is no key set, a set beyond the limits of krypt and a set
  without a usable key now fail, so the next call asks again, and `cached` hands out the keys it had for up to one more
  hour while its source fails. A key the authorization server withdraws during such an outage is accepted for that long.
- **The marks of a schema hold wherever the schema is used.** `x-kapi-sensitive`, `readOnly`, `writeOnly` and
  `x-kapi-ignore` worked only on the property itself. On the target of a `$ref`, in `allOf` or in a choice with `null`
  they had no effect and no diagnostic told, so a password was printed by the `toString` of its model and a caller could
  set a field that is only read. The marks are followed through all of these places now, also for the fields of a form.
  A property is masked as well when the items of its list or the values of its map are sensitive, and so is a sensitive
  body in the result of a client, in the response of a service and in the message of a channel. **Generate the code
  again to get the masks and the models.** A property that disappears from a model to write was marked `readOnly`.
- **The cost of a multipart form no longer grows with the number of its parts.** Every part copied what followed it as
  often as five times, so 99 small parts before one of 4 MiB allocated 2 GiB instead of 47 MiB. A form read as a whole
  and one that arrives in pieces are read with one copy now.
- **A compressed upload is inflated piece by piece.** `Upload` and `MultipartUpload` held the whole inflated body in
  memory although their documentation promises the opposite. They hand out pieces of at most 64 KiB now and keep at most
  4 MiB of compressed bytes. A handler sees the pieces before a checksum at the end of the body is checked, as it does
  with a body that is cut short: it keeps what it stored only once `read` returned.
- **A stream holds only the content of its own answer.** A call that a token source, an interceptor or `opened` made
  through a client of kapi while a stream opened wrote its answer into that stream: a token of a login appeared as the
  first item, the source saw an empty answer and the stream ended with `CredentialMissing`, and a call inside of
  `opened` ran `opened` again and again. During `events` such a call lost its time limit as well. The sink of a stream
  belongs to its call now instead of the coroutine, so a call inside of a stream behaves as it does outside of one.
- **What a free-form field accepts can always be served again.** JSON such as `1e999`, `NaN`, `abc` or `0123` was
  accepted in a field without a fixed type, and every later response that contained the record failed with 500. kapi
  reads JSON itself now, accepts only the words, numbers and escapes RFC 8259 defines, and refuses others with 400, in
  typed fields and in parameters as well: `01`, `+1`, `1.`, `1f`, `0x1p3`, `TRUE` and a number or a flag in quotation
  marks. An object that repeats a member is refused, as in CBOR. An application that needs more sets `isLenient`,
  `allowComments`, `allowTrailingComma` or `allowSpecialFloatingPointValues` in the `Json` of `codecs { }`. **This
  changes the default** for clients that send texts as numbers.
- **Integers never wrap around.** A number from 2^64 on was read as another one by kotlinx.serialization and passed
  `minimum` and `maximum`; an integer outside of the range of its type is refused now, in bodies and in parameters. An
  integer may be written with a fraction of zeros, such as `5.0`.
- Numbers of a free-form field keep every digit when they are written again, and such a field may nest seven eighths of
  `maxDepth`, 56 levels by default, so that a client can still read it inside of a list.
- An action of an overlay changes every node once, however often its target selects it. A `remove` whose target matched
  the same entry of a list twice, such as `security[?@.key, ?@.legacy]`, took the next entry away as well, which left
  the operation open without any diagnostic. The matches are merged by their place now, so such a target is no longer
  refused for an object either.
- `openapi.overlay.security`, a warning, names an operation or a document that a `remove` leaves without a requirement,
  so that every caller is admitted there.
- **Several parameters in one segment reach the handler with their values.** Templates such as `/files/{name}.{kind}`
  and `/reports/{year}-{month}` handed empty texts to the handler and matched every segment, and a name such as
  `{path...}` was a wildcard of Ktor. Every parameter takes at least one character now and never more than its segment,
  a path that lacks one is answered with 404, and of two templates that match, the one with more fixed text is served.
  `mockApi` and `contractCheck` match with the same code.
- **A value above its limit costs no further work.** The generated check ran the `pattern` of a text that broke its
  `maxLength`, and that of every item of a list above its `maxItems`, so a request of about 1 KB could take most of a
  second. The limit comes first now: when `maxLength`, `maxItems` or `maxProperties` is broken, the pattern,
  `uniqueItems` and the elements of the value are left alone, and the violation names the limit. **Generate the code
  again to get this order.**
- **Clients behind a reverse proxy can have a quota each.** The rate limit counts callers without a principal by the
  address of the connection, which behind a proxy is the same for all of them, so one client could use up the budget of
  everybody. `trustedProxies` in `install(Kapi) { }` names the networks of the proxies whose `X-Forwarded-For` the
  server believes; the client is the last address of the field that no trusted proxy has, so what a client writes into
  the field itself never counts. A transport that verified the address by other means, such as the PROXY protocol, hands
  it over as `PeerAttributes.clientAddress`. Both are read into the new `Peer.clientAddress`, while `Peer.address` stays
  the address of the connection. Without either nothing changes, and no forwarding header is believed. The documentation
  of `rateLimit` and `RateLimitKey` describes a server behind a proxy and behind a load balancer on the level of TCP.
- **Every query parameter of a call reaches the server.** The client handed its URL to Ktor as text, and Ktor read the
  query again: it dropped every parameter after the 1000th without an error, such as a filter for a tenant or an API
  key that follows a long list, and put names that are equal or differ only in case together. The client writes the
  query itself now, in the order and spelling of the call, of a destination, of a `Location`, of the next page of
  `linkPages` and of the handshake of a channel. What a URL cannot carry in the query of a destination or of a server
  is percent-encoded, and nothing else in it is changed.
- **Failed credentials count against a rate limit.** `rateLimit` counted a request only once it was authorized, so
  passwords, API keys and webhook signatures could be guessed at any speed although a limit was set. The server now
  counts failed credentials and signatures by the address of the client, over all operations and channels, and
  answers an address over the limit with 429 and a `Retry-After` before it checks another one. The numbers are the ones
  of `rateLimit`; `authenticationLimit(failures, per)` sets its own, also without a `rateLimit`, and
  `authenticationLimit(null)` turns it off. **This changes the default** of a server with a `rateLimit`: behind a proxy
  that `trustedProxies` does not name all callers share one address, so failed credentials of one count against all of
  them. Name the proxy there, or raise the limit or turn it off.
- **`RateLimitKey.Address` counts every request**, before its credentials or its signature are checked, instead of only
  the authorized ones.
- **A redirect to another origin leaves every key of the call behind.** The client removed `Authorization`, `Cookie`,
  `Proxy-Authorization`, `DPoP` and the fields of its security schemes, but an `X-API-Key` or a field of
  `sensitiveHeaders` that an interceptor or a parameter had set went to the other host. A hop to another origin now
  goes without every field that always counts as sensitive, without `sensitiveHeaders`, whoever set them, and without
  any other field an interceptor added. `crossOriginHeaders` of the redirect policy names the fields of interceptors
  that may cross, such as `traceparent`; it never lets a sensitive field through. Hops on the origin of the call keep
  their fields.
- **A cancelled call no longer ends the OAuth session of all others.** A call that gave up while the source renewed its
  token lost the rotated refresh token, and the server revoked the grant when the used one came back. The request now
  runs in the scope of the `HttpClient` and its result is always kept; a caller cancels only its own wait. A new refresh
  token is kept as well when the access token next to it is refused. `revoke()` waits for a running renewal, so it
  revokes the refresh token that one brought.
- **A value an interceptor may not send stops the call.** An interceptor that set a header value with an umlaut, a path
  segment of `..`, a query string that is no UTF-8 or a body no codec wrote had the value dropped and the call sent
  without it, because the client read `Call.refusal` only before the interceptors ran. The client checks it after every
  interceptor before the call is sent, also for streams, and ends the call with the same failure as before `execute`.
  The KDoc of `CallBuilder.header` names the characters a value may hold.
- **A replayed delivery is recognized whatever signature it carries.** A `ReplayGuard` remembered the bytes of the first
  valid signature, so a captured delivery passed again with another one of its signatures, or with the second signature
  that follows from every ECDSA signature without the key. `MessageSignatureVerifier` now hands the guard the SHA-256
  digest of the signature base and uses up every valid signature of a delivery together. When the resolver fails for one
  of several signatures, a verifier with a guard throws, which is answered with 503, instead of accepting the others.
- **A delivery is remembered until the policy refuses it**, including the last second, in which it could be replayed
  because the policy counts whole seconds.
- **A signature that covers `Content-Digest` needs one that matches also when no content arrives.** A delivery whose
  body was removed on the way was accepted.
- **Roles demanded of Basic credentials and client certificates are enforced.** A document can demand roles of every
  security scheme, and the generated server carried them along without checking them for `http` `basic` and `mutualTLS`,
  so every authenticated caller reached such an operation. `BasicAuthorizer` and `CertificateAuthorizer` now answer 403
  when `Principal.roles` lacks one of them. **This makes existing documents stricter**: a verifier that returns
  principals without roles has to add them where a document demands any.
- **Compiling a schema and validating a value stop at a limit instead of running out of memory.** Several limits were
  checked after the work, or counted the result and not the effort, so a schema of 25 bytes or a harmless `anyOf` with
  a large value could end in an `OutOfMemoryError`:
  - A count such as `maxLength` with a huge exponent is decided without writing the number out.
  - `anyOf` and `oneOf` keep at most one error more than `maximumErrors` while their outcome is open.
  - `properties`, `required`, `dependentRequired`, `dependencies`, `additionalProperties` and `format` spend steps for
    the names and characters they read. A validation close to `maximumEvaluationSteps` can be refused earlier now.
  - `enum`, `const` and `uniqueItems` compare values in place instead of writing each of them out, so a text that a
    document shares through an alias is read once. A `const` beyond `maximumLiteralNodes` is refused before it is read.
  - The compiler keeps the place of a subschema as a link instead of its whole address, reads every part of a document
    once, and reports `maximumSubschemas` while it reads.
  - The `SchemaLoader` is called at most `maximumDocuments` times, as its documentation says, also when it knows none
    of the documents.
- A scope of a security requirement that is no text, such as `orders: admin` without quotes, is an error at its place.
  It disappeared from the document, so that a generated server asked for a valid token but no longer for the scope.
  The names of `dependentRequired` are checked in the same way.
- A warning no longer hides an error of the check against the official schema of OpenAPI or AsyncAPI, and neither does a
  message of the YAML parser, such as the one about an unknown directive. Only an error of the reader at the same place
  keeps the check silent, because the document is refused anyway. A check that could not finish is reported beside a
  warning as well.
- **A stream of events resumes with the event the connection cut.** `ServerSentEventReader` took the ID of an event
  over with its `id` line, so when the connection broke before the end of that event, `events` named it in
  `Last-Event-ID` and the server went on after it: the event was lost without an error. An ID takes effect with the
  empty line that ends its event now, as the WHATWG HTML standard §9.2.6 demands, also for an event without data.
- **`Timeout.request` bounds the whole call.** It limited each attempt on its own, so with the retries, the pauses
  between them, a `Retry-After` of the server and the second attempt after a 401 a call of one second took twelve and
  more, and the server had a say in it. The time runs from `execute` now and covers the credentials, every attempt and
  every pause, also under a policy of the application. The default retry makes no attempt whose pause does not fit and
  ends the call with its last answer at once. **A call that relied on the time per attempt needs a larger
  `Timeout.request`**; an attempt can have a limit of its own with a time limiter of kontinuity in `resilience`.
- **`Timeout.socket` works on every engine.** The Java engine of Ktor ignores it, so a stream whose server went silent
  stayed open for good and `events` never connected again. kapi measures the pause between two reads itself, for
  streams and for whole answers, and ends the call with `CallFailure.TimedOut`. For a call without a body it bounds
  the wait for the head of the answer too. A socket timeout of the engine that surfaced as `Unreachable` is
  `TimedOut` as well.
- **A failing token endpoint no longer queues calls.** Every waiting call sent a token request of its own after the one
  before it had failed. Callers now share one request, one discovery and one sign-in with its result, a failure too,
  and after two failures in a row that may pass the source pauses for two to ten seconds.
- **`Timeout.request` covers the wait for the credentials**, of a call, a stream and the opening of a channel. **A call
  that starts an interactive sign-in ends as `TimedOut` when the user takes longer**, while the sign-in goes on for the
  next call; ask the source for a token before the first call to wait without a limit. A sign-in ends after 15 minutes
  or once every caller was cancelled.
- Reading a Swagger 2.0 document no longer throws an `IllegalArgumentException` for a document that is wrong, and the
  rewriting to OpenAPI 3 no longer drops what it does not understand. The document is reviewed before it is rewritten,
  and a mistake that the rewriting would hide is an error at its place, as it is in OpenAPI 3:
  - a value of the wrong type, such as `required: 'true'` on a form field or `parameters` as an object,
  - an unknown field of a body parameter, a form field or a security scheme, such as `maxLenght`, and a form field
    without a name,
  - a field of OpenAPI 3 that the rewriting itself writes, such as `components`, `requestBody` or the `schema` of a
    header,
  - a second body, form fields next to a body and two form fields of one name (`openapi.parameter.duplicate`),
  - a media type or scheme that a list repeats (`openapi.field.duplicate`, which a severity policy can lower).
  Whatever else keeps a document from being rewritten is reported as `openapi.upgrade.failed`.
- A shared response is read with the media types its operation produces. When the response lies in another document, a
  warning says that they are lost.
- A reference to a parameter by its position, such as `#/paths/~1pets/get/parameters/1`, hits the same parameter after
  the rewriting took a body, a form field or a content type out of the list, and is refused when it names one of these
  from another document.
- **A reply never sends more or fewer bytes than it declares.** On the CIO engine the server sent the content of a
  reply to `HEAD` along, for problem replies too, and wrote every byte of a `stream` whatever length it declared, so a
  client that keeps its connection read the rest as the beginning of the next reply. A reply to `HEAD` now carries the
  status, the header fields and the `Content-Length` alone and never runs the producer of a stream; a stream with more
  bytes than its `length` stops before the first one too many, and one with fewer closes the connection.
- **An upload never sends more bytes than it declares.** The client sent every byte of a streamed upload whatever
  `length` the call named, and `Upload.length` of the server gave the length of the compressed bytes for a compressed
  upload while `read` returns the content; a service that passed both on made the next server read the excess as a
  request of its own, which the caller wrote. `Upload.length` is now `null` for a compressed upload, the client fails
  the call and closes the connection before it sends a byte too many and when there are too few, and an answer the
  client decoded, whole or as a stream, no longer carries the `Content-Length` of its coded bytes.
- **A WebSocket route demands the security of its server and that of its operation.** When an AsyncAPI document declared
  security on both levels, the generated route demanded only that of the operation, so a caller without the client
  certificate or the tenant key of the server was admitted. AsyncAPI demands both, and the route does so now, for every
  combination of their alternatives and for security that comes from a trait. The generated client presents both
  credentials; a client certificate still comes from the TLS configuration of the application. **Generate the code
  again if a document declares security on a server and on an operation.**
- **A number of an XML document that is none is refused.** `NaN`, `INF` and `Infinity` were read into fields of the
  type `Double` and `Float` and passed every `minimum` and `maximum`. The XML codec refuses them now with a failed
  decoding, which a server answers with 400, and also the notations only Kotlin knows, such as `0x1p4` and `10d`. A
  number that is not finite is no longer written to XML either: encoding it throws, as JSON always did. **This changes
  the default** for applications that exchange `NaN` in XML on purpose; declare such a field as a string. The
  same holds inside of a polymorphic type, where the notations only Kotlin knows are still read.
- **The rules of a generated model hold for `NaN` as well.** `minimum`, `maximum` and their exclusive forms ask whether
  the number lies inside of the limit now, so a `NaN` that a codec of the application or a caller hands over is reported
  as a violation, also inside of a list. Generate the code again to get the check.
- `Headers.double` and `Headers.float` return `null` for `NaN`, `Infinity` and the notations only Kotlin knows.
- **A part of a multipart body without content no longer swallows the next one.** Where the delimiter followed the
  header fields of a part right away, as RFC 2046 allows, the decoder read it and the whole next part as content, so a
  field of a form was missing without a message, and another parser in front of the server saw a different form.
- **`MultipartFormData.encode` refuses content that starts with the delimiter.** It only found one behind a line break,
  so with a fixed boundary the content of one part could add another part to the body.
- Integers from 2^64 on no longer wrap around, and texts, repeated members and literals that are no JSON are no longer
  read as numbers and flags in typed fields and parameters; see the entry about what a free-form field accepts.
- **An `x-kapi-*` keyword without an effect is refused in AsyncAPI documents.** On servers, channels, operations,
  messages and the parameters of a handshake, keywords such as `x-kapi-rate-limit` and typos had neither an effect nor a
  diagnostic, so a channel ran without the limit its document declared. They now end the generation with
  `codegen.extension.site` or `codegen.extension.unknown`, as in OpenAPI documents.
- **The generator reports every `format` it does not check** with `codegen.schema.unchecked`, such as `uuid`, `uri`,
  `date` and a misspelt one, also for the parameters of a WebSocket handshake. `int8`, `int16`, `uint8`, `uint16`,
  `uint32` and `double-int` are checked as the range of their numbers. The message for a `number` of the format
  `decimal`, whose value is rounded to a `Double`, names `x-kapi-type` as the way to an exact type.
- **A number no `Double` holds ends in a diagnostic.** A `minimum`, `maximum`, `multipleOf` or `const` with some hundred
  digits aborted the generator with an exception before any report was written, and an enumeration of the format `int32`
  with a larger value became Kotlin that does not compile. Both are refused with `codegen.schema.unsupported`.
- **A name of a document can no longer place a link in the SARIF report.** Backslashes and square brackets of a message
  are escaped.
- **`toString` of generated classes shows text of a peer on one line**, with control, format and separator characters
  escaped, so a value that is logged cannot forge a line or control a terminal. A text of more than 1,024 characters is
  shortened and says so.
- **The reason of content that cannot be read no longer quotes it.** `Decoding.Failed` and the `Malformed` answer of
  generated clients held the message of the JSON parser with an excerpt of the content, which could hold credentials.
  The reason of JSON, CBOR and YAML now names the offset, the path and the fields that are missing.
- `OpenApi.compare` and `kapiCompatibility<Name>` see every alternative of the security of an operation. Alternatives
  that name the same schemes counted as one, so that a scope that is now enough beside another one went unnoticed.
  Scopes are compared scheme by scheme, and `oauth2MetadataUrl` belongs to what makes a scheme.
- `AsyncApi.compare` compares the security schemes of servers and operations, their scopes and what a scheme demands.
  It only told whether there was any security. New codes: `security-requirement-removed`, `security-requirement-added`,
  `security-scope-added`, `security-scope-removed` and `security-scheme-changed`.
- **An empty path value no longer calls another operation.** The client refuses a path parameter that would be written
  as an empty segment with `CallFailure.PathRefused`, as it refuses `.` and `..`, and the server answers a path with an
  empty segment in the middle with 404. Before, `DELETE /users//sessions` ran `DELETE /users/{id}` with the id
  `sessions`.
- **The client percent-encodes cookie parameters, as the server decodes them.** Text such as `100%` or `a%0D%0Ab`
  arrived changed or was refused. A comma inside a part of a list or an object is encoded too.
- **Another document or baseline with the same name and content is no longer taken for the old one.** The tasks of the
  Gradle plugin did not see where below `root` the document lies, although that decides which files a relative `$ref`
  reaches. A change of `source` or `baseline` to a copy beside other files stayed `UP-TO-DATE`, and two modules could
  get each other's code from the build cache. `specificationPath` and `baselinePath` are inputs of the tasks now.
- **The name of a referenced file no longer adds lines to the build log.** The rendered diagnostics and the failure of
  the task escape the path as they escape the message. The JSON report keeps the name as it is.
- **The device flow waits no longer than `maxWait`.** A long `interval` of the server held the call, and with it every
  other caller and `revoke()`, for up to 24 hours.
- **An authorization response without `iss` is refused while the metadata of the issuer are unknown.** They are read
  before the user is sent to sign in; expired metadata that could not be fetched again switched the check off. **This
  changes the default** for a source with an `issuer` that publishes no metadata: its responses now need `iss`.
- **An asserted `format` checks numbers.** With `isFormatAsserted`, the formats `int32`, `int64`, `float` and `double`
  accepted every number and refused strings such as `"abc"`. They check numbers now, and a string is valid as JSON
  Schema asks; every other format checks strings as before. This also applies to `contractCheck`.
- **A meta-schema that requires the format-assertion vocabulary refuses unknown formats.** A misspelled `format`
  switched the check off without a word. It is an error of the compilation now, `schema.format.unknown`
  (`DiagnosticCodes.FORMAT_UNKNOWN`). With `isFormatAsserted` alone, an unknown format still accepts every value.
- **Channels check the `Origin` of a browser.** Every page could open a channel that authorizes by a cookie, Basic
  credentials or a client certificate in the name of its visitor. Such a handshake now needs the origin of the server or
  one of `allowedOrigins`, or none as from a client that is no browser, and is refused with 403 otherwise. **This
  changes the default**: a page on another host, or behind a proxy that rewrites `Host`, needs its origin in
  `allowedOrigins`.
- **Token introspection denies a token whose `exp` or `nbf` is present but no number**, instead of taking it for one
  without a time, and reads one with decimal places.
- **A client that introspection names only by its `client_id` is a principal of the kind `Service`**, no longer a user
  of the same name.
- **The header fields of API keys are masked by themselves** in `Headers.toString`, for handlers, admissions and
  handshakes, whatever the document calls them.
- **Callers of a rate limit are told apart by id, kind and tenant**, and by all their principals when an operation
  demands several schemes at once, so tenants and the users of one app no longer share a budget.
- **One request no longer keeps a place in the rate limit for ten minutes**, but for one period, and an IPv6 address
  counts by its /64 network, so one network cannot fill the 10,000 places of an operation.
- **Refused webhooks, bodies, uploads, queries, header fields and handshakes are logged** as the documentation promised.
- **Repeated records are counted per operation** and per status, code or type of failure instead of once for the whole
  server, so a flood in one operation no longer hides the first failure of another.
- **The secret scan of the build reads every module.** Trivy skips paths such as `kapi-runtime-testing` and
  `kapi-spec-testing` unless told otherwise, so a token in one of them would have gone unnoticed. The rule for
  hardcoded credentials also recognizes a constant with a type, such as `val password: String = "..."`.
- The hosts `nodejs.org`, `github.com` and `download.jetbrains.com`, which the build declares in its settings, are on
  the list of allowed repository hosts.
- **A security requirement never weakens in the generator.** A key that led to no security scheme was dropped, and a
  requirement of nothing but such keys admitted everyone; generating from the partial document of a refused reading was
  enough. The generator refuses the operation with `codegen.operation.unsupported` now.
- **`linkPages` resolves a link against the page a redirect led to.** It used the URL of the call, so a page on another
  origin chose which path of the API the client asked for next with its credentials, and a relative link behind a
  redirect led to a wrong path. A page on another origin that names a next one ends the flow with
  `CallFailure.CrossOrigin`.
- **A credential no header may hold is not sent.** A token with a character outside of ASCII, such as a byte order mark
  or an en dash, ended as `Unreachable` with the Java engine and counted against the server, so one tenant with such a
  token opened the circuit breaker for all of them. In a header it ends as `CallFailure.CredentialMalformed` now,
  before the call is sent; in the query and with `Basic` it is encoded as before.
- **A channel of a client holds few large messages.** It held up to `incomingCapacity` messages for a slow collector,
  however large, which were 256 MiB with the defaults, and more while a request waited. It now stops reading once these
  messages have `maxMessageBytes` together, 4 MiB by default, and closes with 1008 at four times that while a request
  waits.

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
