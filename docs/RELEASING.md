# Releasing

Every push to `master` starts the [release workflow](../.github/workflows/release.yml). It runs the tests, builds and signs the APK and the bundle, and publishes them as a GitHub release with the tag `v<versionName>+<run number>`.

1. Work on `develop`, or on a branch that starts from it.
2. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and move the `[Unreleased]` notes of the [changelog](../CHANGELOG.md) to the new version. Google Play refuses a bundle whose `versionCode` it already has.
3. Merge `develop` into `master`.

A manual run of the workflow on `master` builds and signs without publishing. Its files stay in the run for 7 days.

## Secrets

Set them under **Settings > Environments > release > Environment secrets**, not as repository secrets: only workflows that run on `master` can read that environment.

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | The keystore file, encoded in base64 |
| `KEYSTORE_PASSWORD` | Password of the keystore |
| `KEY_ALIAS` | Alias of the key |
| `KEY_PASSWORD` | Password of the key (the same as the keystore for a PKCS12 file) |

CoreUI needs no secret: the workflow reads it with its own token.

## Signed build on your computer

Set `KEYSTORE_FILE` (the path of the keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` as environment variables, then run:

```bash
./gradlew :app:assembleRelease :app:bundleRelease
```

Never commit the keystore or its passwords. If the key is lost, installed copies of the app can no longer be updated.
