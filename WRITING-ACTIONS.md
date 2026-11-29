# Writing Actions for FUTO Keyboard

This is a modified, unofficial, non-commercial build of FUTO Keyboard, based on
upstream `0.1.30`. See [LICENSE.md](LICENSE.md) and [NOTICE](NOTICE). FUTO's payment
options are unchanged. The Android package `org.futo.inputmethod.latin.writing`
lets this build install alongside the official keyboard.

## Grammar

1. In keyboard settings, open **Actions → Grammar**. Set the provider URL, model
   ID and API key (if required). You can change the editing prompt here, too.
2. In another app, highlight the text to fix. Open **All Actions → Grammar**.
   You can pin Grammar or move it to Favorites in the normal action editor.
3. Check the destination and tap **Send**. Read the preview and tap
   **Replace selection** to insert it. Nothing is copied to the system clipboard.

Use a full Chat Completions URL, for example:

| Provider | URL | Model |
| --- | --- | --- |
| OpenAI | `https://api.openai.com/v1/chat/completions` | `gpt-4.1-mini` or another available chat model |
| Ollama on your LAN | `http://192.168.1.20:11434/v1/chat/completions` | Exact name of an installed model |
| Local server on the same phone | `http://127.0.0.1:8080/v1/chat/completions` | Model ID advertised by the server |
| Other providers | Their OpenAI-compatible HTTPS URL | Their model ID |

The server must be reachable from the phone. `127.0.0.1` means the phone itself,
not another computer. This app doesn't run a model itself. Providers with
different API formats need a compatible gateway or another adapter; there is no
silent fallback between providers.

## Design and privacy

The built-in action registry gives Grammar a stable ID. The action window
owns the send, preview and replace flow; it stores no text history. The first
implementation has one editable preset. More named presets can reuse the same
window pattern and provider interface. Incompatible APIs would use separate
provider implementations rather than changing the editor path.

The action only reads the highlighted selection, not the surrounding field.
It disables itself in password fields, editors requesting no personalized
learning, and this app's own settings fields. It won't replace text if the
selection or editor changed while waiting. Provider settings and API keys are
encrypted with the Android Keystore and excluded from backups. The app does
not log selections, responses, or keys. The configured provider may retain
what it receives.

HTTPS is required with an API key. Plain HTTP is only supported without a key,
and only for literal loopback or private IPv4 addresses. Prefer HTTPS even on
your LAN. No redirects are followed.

## Build and verification

The `Build Writing Actions release APK` workflow runs the unit tests, builds
the minified stable release variant, and verifies its package and signature
before uploading the APK as an artifact. It requires the dedicated
`FUTO_WRITING_SIGNING` GitHub Actions secret. No build runs on the phone.

Manual device checks: select multiline text in a normal editor, preview and
replace it; retry with a bad key and confirm the text stays; switch fields
while waiting; verify password and incognito editors refuse to send; run
against both a cloud and a local provider. Selection support can vary by app.
