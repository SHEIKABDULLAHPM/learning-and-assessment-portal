# Let's Encrypt / ACME state

**This directory's `conf/` and `www/` trees are NOT tracked in git, by design.**

`conf/accounts/<host>/directory/<account-id>/private_key.json` is the **ACME
account private key**. It is the account's identity to Let's Encrypt: anyone
who holds it can complete challenges *as this account* and therefore obtain
valid certificates for the registered domains.

Committing it is a **critical** credential exposure. The path is covered by
`.gitignore`; the files are generated on the host by the proxy's ACME client
(Caddy) when it first requests a certificate.

## If the key was ever committed

The key stays valid until it is revoked — a `.gitignore` entry does **not**
undo an already-published secret. Do all of the following:

1. **Revoke / rotate the ACME account key** with the CA (Let's Encrypt
   account key management). This invalidates the exposed key.
2. **Purge it from history** (rewrite + force-push), and rotate every other
   credential that ever shared that history:
   - `JWT_SECRET`
   - `SECURITY_EVIDENCE_ENCRYPTION_KEY`
   - `AI_SERVICE_API_KEY` / `AI_CALLBACK_SECRET` / `AI_SECRET_KEY`
   - `MYSQL_ROOT_PASSWORD` / `SPRING_DATASOURCE_PASSWORD`
   - the Judge0 `AUTHN_TOKEN` and service passwords
3. **Re-issue the certificate** for the affected domain from the new account.
4. Audit the CI logs / forks / clones that may have ingested the key.

## Fresh clone

Nothing to do here — the proxy generates the account state on first start.
