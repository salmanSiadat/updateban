# Build and release

- Source baseline: the tested 0.8 redesign. The first public candidate is 0.8.1 (versionCode 11). Production application ID: `ir.robino.releasewatch.oss`. Development builds use `ir.robino.releasewatch.oss.dev`. Do not change the production ID after publication.
- Android Studio: import the project with JDK 17+ and Android SDK Platform 35. Build Debug to run a local development copy. The Gradle project uses Android Gradle Plugin 8.7.3 and Gradle 8.9.
- CLI: Bash 4+, JDK, zip, Android platform 34+ and SDK build-tools 34+. Set `ANDROID_JAR` (absolute path to `android.jar`) and `BUILD_TOOLS` (absolute build-tools directory), then run `bash build-cli.sh dev`. Optionally set `ECJ_JAR` to an Eclipse compiler jar if using a JRE without javac. The local development signer is not an official release signer.
- JVM checks: JDK 17+, [ECJ 3.39.0](https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.39.0/) and [org.json 20240303](https://repo.maven.apache.org/maven2/org/json/json/20240303/). Set `ECJ_JAR` and `JSON_JAR` to those jars, then run `bash run-tests.sh`. These jars are test/build inputs, not dependencies packaged into the APK.

## One-time maintainer setup

1. Decide who controls releases and keep the release keystore in the maintainer's protected local storage with an encrypted backup. Never commit or send either the keystore or its password. Use [Android Studio's signing guide](https://developer.android.com/studio/publish/app-signing) to create and protect the private key. Use a dedicated release signer; do not reuse a preview/debug signer.
2. Record the **public** SHA-256 certificate fingerprint from `keytool -list -v -keystore <absolute-keystore-path> -alias <alias>`. This does not expose the private key. Optionally publish it in the first official release notes so users can verify future downloads. For any registration requirements that apply to distribution outside Play, use the [Android Developer Console guidance](https://developer.android.com/developer-verification/guides/android-developer-console).
3. Verify that generated builds are tested with the intended package and signing certificate. A new APK can replace an installed release in place only when identities are compatible (including package ID, signer and version code); old independent previews need a one-time JSON migration.

## Every tagged release

1. Increase versionCode in `app/build.gradle` and `app/src/main/AndroidManifest.xml` and update versionName in both. Run the tests. Do not delete the previous install or clear data when checking upgrade behavior.
2. Set `RELEASEWATCH_KEYSTORE`, `RELEASEWATCH_KEY_ALIAS`, `RELEASEWATCH_STOREPASS`, `RELEASEWATCH_KEYPASS`, and `RELEASEWATCH_CERT_SHA256` in a local shell only. Provide passwords through a protected input or from a local secret manager, not as literal shell-history values. The CLI release mode fails if release credentials or the trusted fingerprint are missing or the signing certificate does not match.
3. Run `bash build-cli.sh release`. The output is `build-cli/ReleaseWatch-<version>-universal.apk`. Use `apksigner verify --print-certs` and `aapt2 dump badging` on that exact APK to confirm signer, application ID and version. Do not upload dev builds or previously generated files from a failed build.
4. Test a clean install and, once an official baseline exists, `adb install -r` over the previous official APK. Check saved repos and preferences survived. Test import of a preview JSON without uninstalling the old app. Keep Play Protect enabled during these tests.
5. On GitHub, create a Release with an accurate tag and attach the checked APK plus its SHA-256 checksum. Publish only after review. If the official APK is incorrectly flagged, use [Google's verification and appeal guidance](https://support.google.com/googleplay/android-developer/answer/2992033), not instructions to bypass device protections.

Preview migrations: export the list from whichever preview still holds it, import into the official build, confirm the list, then decide separately whether to remove the preview. The current JSON schema does not transfer global preferences.
