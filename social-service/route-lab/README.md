# Route selection lab (not in the client JAR)
This small, transport-independent prototype exercises route and credential-boundary decisions. It does not provide an operating public backup, perform network requests, or change stored origins. All endpoints in the tests are synthetic .invalid names.

Production prerequisites: a verified, separately hosted, project-owned TLS endpoint for the **same** store; a fail-closed pinned list; a reviewed privacy notice naming the additional data processor; the player's separate opt-in for that exact endpoint; certificate verification on both links; no redirects/logged tokens or bodies; a bounded anonymous canonical health probe and consistent response limits. Do not configure a custom relay as a fallback for an official bearer. Its account is distinct. Retain the canonical account's per-identity backoff; 429 and application-level rejections are not connectivity signals. After an ambiguous write, check state/history and never auto-resend. Probe success alone is not evidence that chat-sized responses work, or that a region is reachable.

The model deliberately excludes transport, timers, signing, deployment and UI. In a live implementation, generation/consent must also be rechecked at dispatch, probes rate-limited, and local transport failures kept distinct from untrusted API strings. Before enabling a real alternate, verify its owner, current operator-controlled domain, provider data-handling rules, independent network and actual create/accept/chat/reconnect on consenting test networks using only synthetic identities. The current product still uses the original endpoint.

Run offline with Java 21+:

    tmp=$(mktemp -d)
    java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" social-service/route-lab/*.java
    java -cp "$tmp" RoutePolicyChecks
