# Vendored SendspinDroid modules

Source: https://github.com/chrisuthe/SendspinDroid
Revision: 1bd9569fb (2026-12-07, Sendspin 1.0.0-rc2 compliance; MIT; see LICENSE).

Only the `shared` and `player` modules and LICENSE are included. No upstream
application UI, settings implementation or Kiosk application code is copied.
The inbound listener (`coordinator/InboundConnections.kt`) is omitted: this host
never accepts server-initiated connections.

Target server: aiosendspin 14.0.0, as pinned by Music Assistant 2.11
(`aiosendspin[server]==14.0.0`). The previous dev.4-dev.6 pin implemented the
pre-rc1 wire (aiosendspin 9.1.1); MA 2.11 closed those connections on reconnect
(1011) and the receiver blocked permanently. That pin and its 9.1.1-specific
patches (`static_delay_ms`, `set_static_delay`) are retired.

Local changes to upstream files:

- `SendSpin.kt` is this plugin's host adapter, not the upstream file: explicit
  outbound connection only, no automatic retry (ReceiverManager owns reconnects),
  encrypted-only, token (`pairing_psk`) pairing only, unpaired access and dynamic
  pairing codes forced off, audio accepted only on a long-term-paired session with
  the player role active, ordered goodbye on shutdown. rc1 behaviour: client/hello
  is sent by the protocol handler in reply to server/hello; nothing is re-sent
  after an in-band re-handshake.
- `MessageBuilder.kt`: `device_info.product_name` is "Mobile Application", the
  category MA's `is_web_player` heuristic requires for `sendspin/pair_web_player`
  enrollment. The real manufacturer is still reported. `ClientHelloFieldsTest`
  expects this value.
- `SendSpinProtocolHandler.kt`: raw protocol payloads (client/hello, sent and
  received messages, parse-failure details) are never logged; pairing material
  must not leak through logs.
- `player/build.gradle.kts` explicitly applies the Kotlin Android plugin because
  Flutter's generated Android project disables AGP built-in Kotlin.

Tests: upstream shared/player tests are retained. `SendSpinLiveInteropTest`
drives the real host adapter over a real WebSocket against a real aiosendspin
14.0.0 server (`tests/interop/scenario14.py`): token pairing via
`initiate_pairing`, the `product_name` MA classification, audio delivery, a
server-side drop, and a reconnect that must authenticate with the stored
long-term PSK without pairing again. Set `SENDSPIN14_PYTHON` (a venv with
`aiosendspin[server]==14.0.0`) and `SENDSPIN14_SCENARIO` to run it.

`SendSpin.connectedServerId` exposes the completed transport handshake's server
identity read-only, separately from the authenticated MA `/info` instance UUID.

Host requirements: Android API 26+, SDK 36, JDK 21.
