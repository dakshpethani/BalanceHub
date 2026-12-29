# Gmail API setup for the BalanceHub sender

Only the operator of the existing CloudOps Gmail mailbox grants consent. Registered users never sign into Google for BalanceHub. An SMTP app password cannot be exchanged for OAuth credentials. Do not change the CloudOps application or reuse another application's client.

## Authorize once

1. In [Google Cloud Console](https://console.cloud.google.com/), select a dedicated BalanceHub project. Enable Gmail API under APIs & Services. No paid service is required for this setup.
2. Open Google Auth Platform. Configure Branding and support contact. Under Audience choose External for a personal Gmail mailbox. While Testing, add only the authorized sender as a test user.
3. In Data Access select only `https://www.googleapis.com/auth/gmail.send`. This [sensitive scope](https://developers.google.com/workspace/gmail/api/auth/scopes) permits sending without granting inbox reading. Do not enable full mailbox access.
4. Under Clients create a Web application client. For this one-time setup register exactly `https://developers.google.com/oauthplayground` as an authorized redirect URI. Keep the client ID and secret private.
5. In Google's [OAuth Playground](https://developers.google.com/oauthplayground/) open settings. Choose server-side flow, offline access, consent prompt and **Use your own OAuth credentials**. Supply the new client ID and secret only on Google's page. Avoid shared browser sessions and recording tools.
6. Enter only the scope from step 3, choose Authorize APIs and select the existing CloudOps Gmail sender. Check the consent screen carefully. Exchange the authorization code for tokens. Securely copy the refresh token to the backend secret store. Do not copy access tokens, screenshots or authorization responses into chat, files tracked by Git or logs. Remove the playground redirect from the client when provisioning is finished.
7. Configure the four Gmail settings in [Email configuration](EMAIL_CONFIGURATION.md). Set BH_GMAIL_FROM to the exact mailbox that granted access. Confirm the sender in a received message. Gmail can rewrite an unauthorized From address. The application deliberately has no permission to inspect the mailbox.
8. If no refresh token appears, confirm the client, offline setting and consent prompt. Reauthorize only this dedicated client if necessary. For revoked access or invalid_grant replace the refresh token and restart. Keep each environment's grants separate.

## Token lifetime and launch

An External app in Testing using gmail.send receives a refresh token that expires after **seven days**. The identity-only exception does not apply. See [Google's OAuth expiration rules](https://developers.google.com/identity/protocols/oauth2#expiration). Before relying on unattended mail, review Google's verification requirements for this audience and sensitive scope, publish the consent configuration as appropriate and authorize again. Tokens can still be revoked. Monitor sanitized AUTH failures and rotate affected credentials.

## Acceptance check

Before moving from Testing to In production, check Google Auth Platform → Audience and Verification Center. Only the sender authorizes Gmail. Receiving an email does not make a recipient an OAuth user. Evaluate Google's [exceptions](https://support.google.com/cloud/answer/13464323) for the actual use case. If required, complete [sensitive scope verification](https://developers.google.com/identity/protocols/oauth2/production-readiness/sensitive-scope-verification) with accurate branding, verified domains, public policy links, justification for gmail.send and a demonstration. Publishing status alone does not establish verification. Issue a fresh offline grant after the transition and repeat the token and delivery checks.

After authorization use three consenting accounts in the app. Record request times locally, check submission results, then check each inbox and spam folder independently. Use each latest code only in the matching verification or recovery form. Confirm single use and new login after reset. Never paste codes into diagnostics. No API success response proves inbox receipt.
