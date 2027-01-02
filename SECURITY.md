# Security Policy

## Supported Versions

Security fixes are released for the latest minor version of the current major release.

| Version | Supported |
|---------|-----------|
| 2.3.x   | Yes       |
| < 2.3   | No        |

## Reporting a Vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub's
[private vulnerability reporting](https://github.com/davils-com/kapi/security/advisories/new),
or by email to development@davils.com.

Please include the affected kapi version, module and target (JVM, Wasm or Kotlin/Native), a description of
the impact, the steps to reproduce it, ideally as a Kotlin test, and any mitigation you are aware of. We acknowledge a
report within three working days and agree on a disclosure date with you.

## Threat Model

kapi is a library and a build tool: it runs in the process and with the privileges of the application or the build
that uses it, and it trusts the platform below it, the JDK on the JVM, the JavaScript host on Wasm and the C library and
OpenSSL 3 of the host on Kotlin/Native, and the Ktor engine the application chooses. It trusts the logger the
application hands it: kapi never writes a body, a credential, a token, a parameter value, the message of a failure or
a header such as `Authorization`, `Cookie` or a signature to it, and a logger that throws never changes a call or a
reply. It assumes that an attacker controls every document kapi reads, every request a
generated server receives and every response, event and frame a generated client receives.

## Known Limitations

- **DNS rebinding.** The destination policy checks a name and, with a resolver, every address it resolves to, but the
  Ktor engine of the application resolves the name again when it connects, and kapi cannot pin the address it
  checked. An application that calls hosts an attacker may name should resolve through the engine itself and pass
  the addresses to `DestinationPolicy.checkResolved`, such as in the `Dns` of an OkHttp engine, or list the hosts it
  calls in `DestinationPolicy.hosts`.
- **Replayed webhooks.** A signature of RFC 9421 can be replayed for as long as `SignaturePolicy.maxAge` and its
  `expires` allow, unless the application remembers accepted signatures with a `ReplayGuard` in
  `SignaturePolicy.replays`.
- **Published descriptions.** A server generated with the artifact `Document` carries its OpenAPI document, and kapi
  serves it nowhere by itself. `ApiDocument.reducedTo` drops what is not mounted, but descriptions and examples are
  published as they are written, and a description names every operation, parameter and schema it covers. Serve it only
  to callers who may know them.
- **Unique models.** `uniqueItems` over strings, numbers and enums is checked by sorting; over models and other
  values it uses `equals` and `hashCode`, so its cost is bounded by the size of the body only.
- **Compression ratios.** A coded body is decoded within `maxDecompressedBytes` and the default ratio of kompress
  (1100 to 1 beyond the first mebibyte), so extremely compressible but legitimate content above that ratio is refused
  as too large.
- **Guessed credentials.** `authenticationLimit`, which `rateLimit` turns on, counts failed credentials by the address
  of the client. Without either, credentials can be guessed at any speed; behind a proxy that `trustedProxies` does not
  name all callers share one address, so one that guesses can lock the others out unless the proxy limits it, and a
  caller with many addresses has many budgets.
- **Queues of WebSocket frames.** Ktor queues the frames of a connection in the `WebSockets` plugin of the application.
  kapi refuses a channel, on the server when it is mounted and on the client before it opens, unless `maxFrameSize` and
  both `channels` of the plugin are bounded, such as with `bounded(16)`. Each open channel may then hold several queues
  of that many frames, each up to the larger one of `maxFrameBytes` and `maxMessageBytes`, so the memory of a server is
  bounded by them times `ChannelLimits.maxSessions`, which counts the channels of one endpoint in one process, not those
  of one caller. Choose the smaller queues the larger the messages are. A client holds at most a few times
  `maxMessageBytes` of messages its application has not collected.
- **Extensions of WebSockets.** `permessage-deflate` unpacks a message before the limits of a channel apply. kapi
  refuses it unless the application sets `ChannelLimits.isExtensionAllowed` and then limits what the extension unpacks,
  such as by the `maxInflatedFrameSize` of `WebSocketDeflateExtension`, which is 256 MiB by default.
- **Tools and the models that call them.** A model chooses tools and arguments from texts an attacker may have written.
  The catalog checks arguments, asks for an approval before a call that changes something and refuses it without an
  `ApprovalGate`, but it cannot tell whether a permitted call is what the user wanted. Offer a model the tools it needs,
  under a principal that may do no more, and treat the result of a tool as untrusted text. `CatalogLimits` keeps one
  principal from taking the places of the others; callers nobody authenticated share them. An `ApprovalGate` that hands
  the question back to the client of the call is not independent of it. An approval lasts for
  `CatalogLimits.approvalTimeout`, also while an approved call asks its user something.
- **Sessions of the Model Context Protocol.** Versions before 2026-07-28 begin with a handshake and keep a session in the
  memory of one process. An endpoint binds it to its principal, limits how many there are, how many requests each
  has open and how long they last, and keeps answers for a client that comes back; without `security` every caller is the same, and whoever knows the id of
  a session can use it. `HandshakeMode.Stateless` and `HandshakeMode.Refused` keep none.
- **Questions to the user of a client.** What a user is asked and answers passes through the client, which may answer by
  itself: an answer is input of the caller, never a proof that a person agreed. A form is no place for a password or a
  key; ask for those on a page of your own with `InputRequest.Link`. What a call wants back with the answers is
  encrypted, bound to the caller, the call and `QuestionSettings.timeout`, but within that time a caller can send it
  more than once. A handler therefore changes nothing before it asked. An approval is taken only once, and only by the
  server that asked for it: with several servers behind one address, lead a caller back to the same one.
- **What the client's own model and folders say.** The answer to `InputRequest.Sampling` comes from the client, which
  may write it itself, and a model may have read what an attacker wrote: check it like any other input. The folders of
  `InputRequest.Roots` are a claim, so a server opens a path only if its own rules allow it.
- **Entries of a call that are logged.** `CallContext.log` sends its text to the caller. Log there neither secrets nor
  details of a failure; the logger of the application is the place for those. `logging()` is off by default.
- **Clients that listen for changes.** Each of them keeps an answer open. A token is checked when the request arrives,
  so a stream could outlive it: after `maxListening`, an hour by default, an authenticated client has to ask again.
  Choose it no longer than your tokens last if a revoked one must not hear anything any more. `SubscriptionSettings`
  limits them, for each principal and all together; without `security` every caller is the same and one of them can take
  every place. A client hears only of what its caller sees, but that a list changed tells when something was added or
  removed.
- **Calls that are tasks.** A task and its result stay in the memory of one process for `TaskSettings.timeToLive`. It
  belongs to its principal; without `security` whoever knows its id can read its result and cancel it. The id is random
  and no list tells of it. A task that ran when its server ended is gone, and with it the knowledge of what it changed.
- **Tools over standard input and output.** `lineServer` checks no credential: whoever starts the process talks to it, and
  every call runs as the principal the application names.
- **Foreign servers of the Model Context Protocol.** A connection holds the tools, prompts and instructions of a server
  to what was approved, but by default it accepts what the server offers the first time; `PinTrust.Nothing` has a
  reviewer decide about that too. A pin covers what a server says, not what it does: a tool can answer something else
  tomorrow under the same definition. Pins and logins last only as long as the process unless the application brings a
  `PinStore` and a `LoginStore`; a `LoginStore` keeps tokens and has to encrypt them. A connection without a `reviewer`
  refuses every change.
- **Logins of a workload.** A foreign server names the authorization server the connection asks for tokens. Where a
  person logs in, they see whose page it is; an assertion, a token to exchange or a refresh token would just be sent.
  A connection therefore hands those only to an issuer the application named in `LoginSettings.clients`, never to one
  that was found. The foreign server does name the scopes it wants besides those of `LoginSettings`, so give a workload
  only the scopes it may use at the authorization server, and use one that binds a token to the `resource` it is for.
- **What a foreign server makes a connection hold.** `ConnectionLimits` bounds a message, a list with all its pages, the
  contents that are kept and an entry of `Connection.logs`. Lower them where many connections share little memory.
- **Questions of a foreign server.** A server writes the text of a form and the address of a page itself, so a handler
  shows both as text of that server, with its name and the whole address, and opens no page before the user agreed. A
  `SamplingHandler` gives a foreign server the model of the application, with its costs and whatever the model knows:
  show the user what is asked and what goes back, and offer the model no tools for it. A root tells a server a path of
  the machine and protects nothing. Without a handler none of this is offered. With `isPassingOn` a call takes answers
  and a state from its caller; a server of kapi encrypts that state, and an application that calls a connection itself
  has to protect it, because it names the task a call goes on with.
- **What a foreign server says by itself.** That something changed is only a reason to ask again: a new definition goes
  through the pins like every other one, and a server that says it all the time makes the connection ask at most once
  per `ListeningSettings.settle` and list. What it logs is text of the server: show it as such, escape it and decide
  nothing by it. A server that says nothing is not one where nothing changed; a subscription
  is renewed after `maxAge` at the latest, and everything known counts as outdated then.
- **Servers that are programs on the own machine.** `kapi-mcp-client-process` starts what the application names, with the
  rights of the application: there is no sandbox, and pins and approvals hold only what the program offers, not what it
  does by itself. A `RemoteServer` from a file, a page or a plugin is a command somebody else wrote, so show the program
  and its arguments to a person and ask before a connection uses it. By default the program sees no variable of the
  application and is named by an absolute path; `isSearched` finds whatever stands first on the `PATH`. A secret for it
  goes into `secretVariables`, never into its arguments, which other users of the machine can read; the variables of a
  process are readable for the same user. What it writes to its standard error is text of the program and may hold
  secrets.
- **The SDK of the Model Context Protocol.** kapi builds on the official Kotlin SDK, which has not reached 1.0. kapi reads
  every message itself before the SDK sees it, with limits of its own, and turns the logger of the SDK off for the whole
  process, because it writes messages and session ids.
- **Deliveries before authorization.** A webhook delivery is read as a whole within `maxRequestBytes` and verified
  before it is authorized, so an unauthorized sender can make the server read that much.
