# Hallstat: Agent & Release Engineering Rules

## 1. Mandatory Google Play `.aab` Output Folder
- Whenever building a release or Google Play Store update (`./gradlew bundleRelease`), copy the signed Android App Bundle (`app/build/outputs/bundle/release/app-release.aab`) into:
  ```text
  /Users/lappy/Github/Medusko Assets /Medusko-AAB-Releases/Hallstat-v<VERSION>-release.aab
  ```
- Never commit `.aab` or `.apk` binaries to git, and never upload `.aab` bundles to public GitHub Releases. Public GitHub Releases attach `.apk` artifacts.
- Always increment `versionCode` in `app/build.gradle.kts` before building a new Play Store `.aab`.

## 2. Semantic Versioning Policy
- Follow `MAJOR.MINOR.PATCH` (with `-beta.N` prerelease suffixes during beta testing).
