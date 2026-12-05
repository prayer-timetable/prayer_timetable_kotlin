# Publishing

Published as `io.github.prayer-timetable:prayer-timetable` to **Maven Central** and
mirrored to **GitHub Packages** by `.github/workflows/release.yml` (macOS
runner, so the Apple targets are built too).

## Triggering a release

1. Set `version` in `build.gradle.kts`.
2. Commit and tag the same version: `git tag -a v<version> -m "prayer-timetable <version>"`.
3. `git push origin main v<version>`.

The workflow refuses to run when the tag does not match `version`.

To re-run an existing tag (for example after adding secrets):

```bash
gh workflow run Release --ref v2.3.3
```

## Secrets

GitHub Packages needs only the automatic `GITHUB_TOKEN` (`packages: write`).

Maven Central is attempted only when **all three** of these repository secrets
exist:

| Secret | Value |
|---|---|
| `MAVEN_CENTRAL_USERNAME` | Central Portal user-token *username* |
| `MAVEN_CENTRAL_PASSWORD` | Central Portal user-token *password* |
| `SIGNING_KEY` | ASCII-armoured PGP private key |
| `SIGNING_PASSWORD` | that key's passphrase |

Create the portal token under https://central.sonatype.com → Account →
Generate User Token. Generate the key with:

```bash
gpg --quick-generate-key "Prayer Timetable CI <ci@prayer-timetable.github.io>" rsa4096 sign 0
gpg --export-secret-keys --armor <FINGERPRINT>
```

## Namespace

Maven Central needs the `io.github.prayer-timetable` namespace verified once in
the Central Portal (Namespaces → Add Namespace → Verify). Because it is a GitHub
*organisation*, it is not granted automatically: the portal issues a
verification key and asks for a temporary public repository named after that key
inside the `prayer-timetable` organisation. Delete that repository once
verified.

## Local

`./gradlew publishToMavenLocal` works without any secrets; pass
`ORG_GRADLE_PROJECT_signingInMemoryKey` / `...KeyPassword` (or the matching
Gradle properties) to sign locally.
