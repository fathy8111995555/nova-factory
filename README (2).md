# Build

## Local build

`app/build.gradle` uses two placeholders that the workflows replace before Gradle runs:

```
sed -i 's/__PACKAGE_NAME__/com.fathyoman.aiagent/' app/build.gradle
sed -i 's/__APP_NAME__/App/' app/src/main/AndroidManifest.xml
mkdir -p app/src/main/assets/www && cp -r ai-agent/. app/src/main/assets/www/
gradle :app:testDebugUnitTest   # Gradle 8.7
```

Do not commit those edits. There is no Gradle wrapper in the repository: use an installed Gradle 8.7.

## Workflows

| Workflow | What it runs |
|---|---|
| `nova.yml` (`nova-build`) | release build, unit tests, lint and generated-file checks on `compose` |
| `nova-emulator.yml` (`nova-emulator`) | instrumentation tests on an x86_64 emulator |
| `ci-test.yml` (`ci-test`) | unit tests on `main` |
| `build-debug.yml` | debug build and emulator test |
| `build-native.yml` | native library build |
| `update-install-test.yml` | checks a new build installs over the old one |

## Signing

Signing happens in CI only, from repository secrets. No keystore is in the repository. `applicationId` is `com.fathyoman.aiagent`; the signing certificate is fixed.

## Licence

No licence has been chosen for this repository. Until one is, all rights stay with the repository owner.
