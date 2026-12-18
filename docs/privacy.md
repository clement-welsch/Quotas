# Quotas privacy notice

[Français](privacy.fr.md) · Applies to the Quotas 1.4 Codex-only Android release.

Quotas is an independent Android app, not an OpenAI product. It has no Quotas account, developer-operated backend, advertising, or analytics SDK.

## Connection and refresh

When you choose to connect, Quotas opens the OpenAI sign-in page in your browser. The bundled Codex App Server uses the approved session to request your account’s Codex rate limits from OpenAI. Requests are subject to the [OpenAI privacy policy](https://openai.com/policies/privacy-policy/). Quotas does not ask for your password and does not upload your historical quota readings to a Quotas server. With a pinned widget, Quotas may refresh quotas in the background.

## On your device

- The Codex engine keeps its session credential file in Android’s private application storage, excluded from Android backup. Quotas does not include credentials in its support summary or CSV exports.
- Quotas stores the last successful quota readings and their timestamps, its display and notification settings, and a local history. The history archive is encrypted using Android Keystore and reopened only for the same verified Codex account. Signing out clears the visible reading and disconnects the local session; it does not by itself erase the retained encrypted history.
- Widget readings may be visible on your home screen, or to anyone who can see your lock screen if you choose to put a widget there. Optional notifications can expose quota information according to your Android settings.
- A CSV or diagnostic summary is shared only on your action. The destination you choose may store a separate copy. The demo uses fictional values and needs no OpenAI account.

## Remove or report

Use **History → Erase my history** while signed into the relevant account. Clearing the app’s storage or uninstalling it removes its local data; files you already exported are not removed. To manage or revoke account access, use your ChatGPT security settings. For questions, use the support channel of the GitHub repository where you downloaded Quotas. Do not post passwords, sign-in codes, tokens, or quota exports in public issues.
