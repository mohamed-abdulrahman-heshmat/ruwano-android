# Release steps (for the owner, on your own machine)

Nobody else should run these. Never paste a password, a keystore or a token into a chat or a commit.

## 1. Create the upload keystore (once)

Run outside the repository folder. `keytool` comes with the JDK.

```bash
mkdir -p ~/ruwano-keys && cd ~/ruwano-keys
keytool -genkeypair -v -keystore ruwano-upload.jks -storetype PKCS12 -alias ruwano-upload -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password (use a long one from a password manager) and your name.

Backup: keep two copies of `ruwano-upload.jks` in two places that are not this computer (for example an
encrypted USB stick and your password manager's file storage), and the password in the password manager.
With Play App Signing a lost upload key can be replaced through Play support, but it takes days.

## 2. Enroll in Play App Signing

Play Console > your app > Test and release > App integrity > App signing. Choose "Let Google manage and protect
your app signing key" (the default for new apps). The first bundle you upload registers your upload key.

## 3. Set the four GitHub secrets

GitHub > the repository > Settings > Secrets and variables > Actions > New repository secret.

| Name | Value |
|------|-------|
| `RUWANO_UPLOAD_STORE_FILE` | The keystore as base64 text (one line), see below |
| `RUWANO_UPLOAD_STORE_PASSWORD` | The keystore password |
| `RUWANO_UPLOAD_KEY_ALIAS` | `ruwano-upload` |
| `RUWANO_UPLOAD_KEY_PASSWORD` | The same password (PKCS12 uses one password) |

Base64 of the keystore:

```bash
base64 -w 0 ~/ruwano-keys/ruwano-upload.jks > ~/ruwano-keys/ruwano-upload.b64
```

On Windows PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\ruwano-keys\ruwano-upload.jks")) | Set-Content -NoNewline "$HOME\ruwano-keys\ruwano-upload.b64"
```

Paste the content of `ruwano-upload.b64` as the secret, then delete that file.

The release job in `.github/workflows/build.yml` runs on a push to `main`. It stops with a clear error when
any of the four secrets is missing.

## 4. Push the branch

```bash
git push -u origin release/store-ready
```

GitHub can print a warning that `app/src/main/assets/models/clip_vision_int8.onnx` (90 MB) is larger than the
recommended 50 MB: the file left the app on 2026-12-23 but is still in the history. This is expected; the limit is 100 MB and
the push succeeds. A model file above 100 MB would be refused: build it smaller or move it to Git LFS first. The local tag
`pre-final-verify` is only a safety mark; do not push it.

## 5. Build the bundle on your machine (optional, instead of CI)

Here `RUWANO_UPLOAD_STORE_FILE` is the path of the keystore file, not base64.

```bash
export RUWANO_UPLOAD_STORE_FILE=~/ruwano-keys/ruwano-upload.jks
export RUWANO_UPLOAD_KEY_ALIAS=ruwano-upload
read -s RUWANO_UPLOAD_STORE_PASSWORD && export RUWANO_UPLOAD_STORE_PASSWORD
export RUWANO_UPLOAD_KEY_PASSWORD="$RUWANO_UPLOAD_STORE_PASSWORD"
./gradlew :app:bundleRelease
```

Result: `app/build/outputs/bundle/release/app-release.aab`.

## 6. Before uploading

- Version: `versionCode 22`, `versionName 0.6.14` (in `app/build.gradle.kts`). Every upload needs a higher
  `versionCode` than the last one.
- Size: the bundle is about 113 MB (113.4 MB measured for 0.6.7; 0.6.8 adds code and text only, no model or
  library; 88 MB before CLIP moved to 8-bit math). Since 2026-12-23 CLIP is replaced by a model half its size: the release APK
  is 102 MB; the bundle was not built again. The 0.6.8 bundle was not built here: a bundle needs the
  upload key, and the build refuses the test key for it. Google Play's limit for the download of the base module is 200 MB.
  The download for one phone is smaller than the bundle (one CPU type only). Exact per-phone size was not
  measured here (needs `bundletool`); Play Console shows it after upload.
- Target API level 36, which Google Play requires for new apps and updates since August 31, 2026.
- Fill in Play Console from `store/play-console-answers.md` and publish the policy from `store/privacy-policy.md`.

## Test build for a phone (not for Play)

Same R8 and resource shrinking as the store build, signed with a throwaway key:

```bash
keytool -genkeypair -keystore ~/ruwano-keys/test-only.jks -storetype PKCS12 -alias testonly -keyalg RSA -keysize 2048 -validity 365 -storepass testonly1 -dname "CN=Ruwano TEST ONLY"
./gradlew :app:assembleRelease -Pruwano.testOnlyKeystore=$HOME/ruwano-keys/test-only.jks -Pruwano.testOnlyPassword=testonly1 -Pruwano.testOnlyAlias=testonly
```

The version name ends in `-TEST-ONLY`. `bundleRelease` refuses this key. A phone that has a build signed with
another key (debug, or later the Play build) must uninstall it first; Android does not install over a
different signature.
