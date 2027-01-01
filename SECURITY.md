# Security policy

Sanyuanse is an unofficial client and stores source account credentials only inside the respective Android app/WebView storage on the device. There is no Sanyuanse-operated server.

## Please do not publish

- account tokens, cookies, refresh tokens or passwords;
- signing keystores, `local.properties`, CI secrets;
- unredacted logcats or screenshots containing usernames, device IDs or private library histories.

## Reporting

- For a vulnerability in Sanyuanse's own code, use [GitHub private vulnerability reporting](https://github.com/lsz5h/sanyuanse/security/advisories/new) for this repository. Do not open a public issue with exploit details before a fix.
- If you accidentally committed a credential, revoke/rotate it at the source immediately; rewriting Git history does not revoke an exposed token.
- For issues in Bika, Pixiv Viewer or third-party services, report them to the respective upstream project.

## Scope notes

- JM/Pixiv native clients include third-party public client constants and community API endpoints to interoperate with the sources. These are not Sanyuanse user secrets.
- Debug builds are debuggable by design. Use properly signed, non-debug release builds for daily public distribution.
- The unified `network_security_config.xml` currently permits cleartext traffic because the bundled JM web source historically expects it. A future hardening task should narrow this where compatible.
