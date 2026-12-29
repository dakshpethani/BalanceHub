# Lost inbox recovery proposal

**2026-12-27 · Review only.** No new endpoint, schema, bypass or support override is active. This proposal covers loss of inbox access while the user still knows their password. Ordinary forgotten passwords continue to use email recovery.

## Enrollment

1. Require a verified address, a signed-in session, a fresh password check and a short-lived challenge sent to the existing inbox.
2. Generate eight independent single-use codes from 128 random bits each. Group characters for manual entry. Show the codes once in a no-store response with instructions to save them offline. Never include codes in URLs, notifications, telemetry or web storage.
3. Store only a per-code keyed digest with a server-held key version, account ID, set ID, creation and use timestamps. Keep the key outside the database. Regeneration invalidates the previous set atomically. Notify the verified address of enrollment or replacement.

## Recovery without the old inbox

1. Require the original account email, current password and one saved code. Apply shared rate limits by account and source before expensive checks. Return a generic error on failure.
2. Lock the account and conditionally consume the code once. Issue a narrowly scoped, short-lived recovery session. It cannot read balances, issue normal tokens or change a password. Invalidate old sessions and pending resets. Send an alert to the old address without disclosing the replacement address.
3. Require proof of the new inbox using a fresh, single-use verification challenge bound to this recovery attempt. Keep the existing email until completion. Check uniqueness again under transaction control. Expiry or cancellation leaves the original email unchanged and the spent code invalid.
4. On success, atomically change the verified address, invalidate remaining recovery codes and all sessions and challenges, cancel outstanding delivery jobs and record a redacted audit event. Send security notices to both addresses. Require normal sign-in and a new enrollment. Preserve the account ID, permissions and financial history.

## Decisions before implementation

- Approve or amend the eight-code policy and the requirement to know the current password.
- Decide whether the final change needs a cooling-off period and a cancellation channel. Review interactions with a compromised old inbox.
- Decide retention and key rotation. Define the support process when both password and inbox are lost or no codes are available. No access based on transaction details, friend endorsements or a support agent changing an email.

## Acceptance checks

Use disposable accounts. Cover simultaneous redemption, wrong account, replay, expiry, regeneration, lost responses, transport failure, existing-address conflicts, key rotation and redaction. Confirm no financial access during recovery and unchanged ledger and wallet totals after completion.

Design references include [NIST account recovery guidance](https://pages.nist.gov/800-63-4/sp800-63b.html#account-recovery) and [OWASP password recovery guidance](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).
