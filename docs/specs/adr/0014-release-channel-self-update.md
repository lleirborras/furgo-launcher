# 0014: Release channel and self-update hand-off

Status: proposed (architect, 2026-11-30). Covers the technical part of draft D-SYS-28. The release channel and the signing-key custody are human decisions (HD-11, HD-04); this ADR assumes the recommendation in `docs/specs/decisions-needed.md` and changes if the owner chooses otherwise.

Context: Head units are often offline and without Play services (REQ-SYS-200). StradaOS checks its official repository, verifies the installed signature and shows a QR code for units that cannot download (`stradaos.md` 2.12.0, `official`). Self-update, channels, signature checks and rollback were not researched (`_gap-check.md` "Update and distribution"). REQ-SYS-210 to -213 and REQ-ENG-041 set the constraints; REQ-SYS-220 forbids network use unless a user-enabled feature needs it.

Decision:
1. Release channel: GitHub Releases of a public project repository. Each release carries the signed APK, its SHA-256, the signing-certificate fingerprint (REQ-ENG-041) and a small feed file `update.json`: version code, version name, APK URL, SHA-256, certificate SHA-256, minimum SDK, plain-text changelog of at most 4 kB. If the repository stays private, self-update is not shipped; "install from file" (REQ-SYS-212) remains.
2. Network permission: the launcher declares `INTERNET` only because of this feature. If this ADR is rejected, the launcher manifest has no `INTERNET` permission, and a manifest test enforces it, which is the strongest form of REQ-SYS-220.
3. Check policy: off by default and offered once in setup (analyst recommendation in the privacy spec, open question 2); at most once per start path; only while Parked; HTTPS through the platform `HttpsURLConnection` with enabled protocols limited to TLS 1.2+ (ADR-0003) and a 10 s timeout; no other request (REQ-SYS-210). The socket factory wraps the platform default and, in every `createSocket` overload, sets enabled protocols to the intersection of the supported protocols with TLSv1.2 and TLSv1.3 (API 26 to 28 do not support TLSv1.3), failing closed when that set is empty; the default `TrustManager` and `HostnameVerifier` are kept, with no custom trust or hostname logic. A unit test checks that the factory delegates to the platform default and changes nothing but the enabled protocols. The network fetch, and with it this test, belongs to T-242 (`docs/backlog/T-242-update-signature-handoff.md`); T-241 decides only when a check may run.
4. Verification before hand-off (REQ-SYS-211): the downloaded file's SHA-256 matches the feed; `PackageManager.getPackageArchiveInfo` reports our package name and a signing certificate equal to the installed app's (signing info on API 28 and higher, signatures below). A mismatch is refused with a plain reason.
5. Hand-off: the `PackageInstaller` session API with `REQUEST_INSTALL_PACKAGES`; the user confirms in the system UI. When the unit does not allow installs from this source and its settings screen does not resolve, the launcher shows the QR code or short URL and the "install from file" route (REQ-SYS-212). How vendor firmware behaves here is a hypothesis to check on the reference unit.
6. Before installing, the update screen offers a backup export (ADR-0011), because Android cannot downgrade without uninstalling, and uninstalling wipes data.
7. Signing: one release key, held only by the human and used only by a tag-triggered release workflow (REQ-ENG-041, `docs/workflow/ci-cd.md`). The plugin SDK embeds this key's certificate digest for its caller check (REQ-PLUG-153); debug SDK builds also accept the debug key.

Alternatives:
- F-Droid or IzzyOnDroid: reaches users who avoid Google; inclusion rules not researched. Can be added later in parallel.
- Google Play: many units lack Play services; Play policy for the launcher's permissions not researched.
- Own website: the project must host and secure downloads; same trust model as GitHub Releases.
- No self-update at all: simplest and no network permission; owners on sideloaded units would rarely update.

Consequences:
- Easier: updates without a store, with a verifiable chain (checksum, certificate) that a support person can check by hand.
- Harder: needs a public repository or another public host; the network permission exists in the manifest even though checks are off by default.
