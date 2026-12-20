# Android TV: local ARM32 server investigation

## Current status

**No local ARM32 server is implemented or verified.** The TV APK for `armeabi-v7a` is a remote client. Do not enable the existing local-runtime install path or replace a working rootfs with an experimental server.

The reported TCL 50Q51K supports `armeabi-v7a` and `armeabi` and reports ARMv8-A in 32-bit mode. Android version and CPU hardware alone do not establish whether a given native binary can run or whether the TV's kernel permits an execution strategy. The pinned OpenCode 1.19.4 release provides Linux ARM64 and x64 binaries but no ARMv7 binary. The app's local runtime currently bundles ARM64-only PRoot and Ubuntu, and `RuntimePaths.localSupported` correctly disables it without ARM64 support.

## Compatibility evidence

- This app targets the OpenCode 1.x HTTP API: for example `GET /global/health`, `GET /session`, and `POST /session/{id}/prompt_async`, plus the `/global/event` stream. See `OpenCodeApi.kt` and `EventHub.kt`.
- An independent [ARMv7 Node-based experiment](https://github.com/Lh29007/opencode-armv7a) targets OpenCode 2.0.31, reports that real ARMv7 operation and model responses have not been tested, and describes missing native functionality. It is not an app dependency and has not been audited or incorporated.
- The upstream 2.0.31 protocol declares `GET /api/info` and different session and message routes/response shapes. Its session list returns a `data`/`cursor` object rather than the 1.x array expected here. See [server information](https://github.com/anomalyco/opencode/blob/v2.0.31/packages/protocol/src/groups/server.ts) and [session handler](https://github.com/anomalyco/opencode/blob/v2.0.31/packages/server/src/handlers/session.ts). Merely changing URL prefixes is not sufficient.
- The QEMU project states that 64-bit guests on 32-bit hosts are not supported in current QEMU releases. See [QEMU removed features](https://www.qemu.org/docs/master/about/removed-features.html). Other experimental emulators or native ports would need independent review and device testing.

## Safe compatibility probe

`python3 tools/tv_local_probe.py --port 4096` identifies an already-running server on the **same machine** using read-only health/info requests. It does not install, start, or expose a server, read sessions, or prove that the full API works. If a server is password-protected, `OPENCODE_SERVER_PASSWORD` can be set in the local environment without placing the password in the command arguments. The probe does not follow redirects or print the password or response bodies.

Run the probe's offline tests with `python3 -m unittest discover -s tools -p 'test_tv_local_probe.py'`.

## Work required before enabling on-TV execution

1. Choose and audit a reproducibly built 32-bit runtime and server compatible with the app's required API; identify licensing and native dependency constraints. Never run a third-party installer blindly.
2. Either reproduce and test the pinned 1.x server on ARM32, or implement and test an explicit 2.x adapter: authentication, provider/model discovery, sessions and messages, SSE, prompt submission, permissions/questions, tools, and file operations. Missing capabilities must be visible, not silently claimed as supported.
3. Test a real ARM32 Android device for installation, local-only listening and authentication, model responses, process lifecycle, data isolation, storage limits, updates and recovery. Test server/API upgrades and preserve existing chats on failure.
4. Only after those checks, add an opt-in installer with verified downloads, rollback, and clear limitations. Keep existing remote and ARM64 paths unchanged.

### Experimental 2.x TV client

The TV build now offers a separate **2.x** button in the classic app. This opens an
experimental, text-only OpenCode 2.0.31 client with server connection, session
listing/creation, text prompts, polling for responses, one-time permission decisions, basic string/multiselect question forms and interruption. A local-address shortcut connects to an already running server on the TV. The
server must already be running and have a working provider configured. Authentication
uses HTTP Basic with username `opencode` and the entered password or pairing token.
Use HTTPS or a trusted network: HTTP exposes credentials and chat contents.

Only the latest 100 sessions and 100 messages are shown. This client does not yet
answer other question/form types, select models, send attachments, stream events,
or all event and tool states. Runs requiring unsupported questions can stall;
use the server's supported client to respond. Its 2.0.31 protocol is not verified
against later 2.x releases. This is a remote client, **not** an ARM32 server or an
on-TV installation. No actual TV or OpenCode 2.x server test has been performed.
