# Releasing Trailkeep for Android

The app ID is `io.github.stoyanovdenislav.trailkeep`, so the app installs next to OwnTracks. The version is set in `project/app/build.gradle.kts` (`versionNameValue`). The version code is computed from it: 0.1.0 becomes 400100000.

## 1. Create the signing key (once, and keep it forever)

Every update must be signed with the same key. **If the key is lost, nobody can update the app any more**: people would have to uninstall it and set it up again.

```sh
keytool -genkeypair -v -keystore ~/trailkeep.release.keystore.jks \
  -alias trailkeep -keyalg RSA -keysize 4096 -validity 36500
```

On a Mac, the `keytool` that comes with macOS is only a placeholder that says "Unable to locate a Java Runtime". Use the one from Homebrew's OpenJDK instead: `/opt/homebrew/opt/openjdk@21/bin/keytool`. Or add `export PATH="/opt/homebrew/opt/openjdk@21/bin:$PATH"` to `~/.zshrc`.

- **Choose a long passphrase** and keep it in your password manager.
- **Back up the `.jks` file in two places**, and not in the git repository. `*.jks` is git-ignored anyway.
- **Note the certificate fingerprint** for the README and for IzzyOnDroid:
  `keytool -list -v -keystore ~/trailkeep.release.keystore.jks -alias trailkeep | grep SHA256`

## 2. Build a signed release APK

```sh
cd project
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home   # macOS with Homebrew's OpenJDK
export KEYSTORE_FILE=~/trailkeep.release.keystore.jks KEY_ALIAS=trailkeep
read -s KEYSTORE_PASSPHRASE && export KEYSTORE_PASSPHRASE
./gradlew :app:assembleOssRelease
# → app/build/outputs/apk/oss/release/app-oss-release.apk
```

## 3. Tag and publish on GitHub

1. Update `versionNameValue`, `latest-version.yaml`, and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500 characters at most).
2. Commit, then tag: `git tag v0.1.0 && git push origin v0.1.0`.
3. Create a GitHub release for the tag, attach the signed APK, and paste the changelog.

People on GrapheneOS can then install and update it with **Obtainium**, pointed at the GitHub releases.

## 4. IzzyOnDroid (fast: usually days)

IzzyOnDroid is an F-Droid-compatible repository that ships the APKs you sign and attach to GitHub releases. Ask for inclusion at https://apt.izzysoft.de/fdroid/ (follow "Inclusion requests"), with:
- the link to this repo and its releases;
- the signing certificate's SHA-256 fingerprint.

## 5. F-Droid main repository (slower: weeks)

F-Droid builds the app itself from the tag, and by default signs it with its own key. That means the F-Droid build and your GitHub/IzzyOnDroid build can't update each other; users pick one source.

1. Make sure tag `v0.1.0` exists, and that `latest-version.yaml` is on the branch named in `UpdateCheckData` (currently `master`).
2. Fork https://gitlab.com/fdroid/fdroiddata and copy `fdroid/io.github.stoyanovdenislav.trailkeep.yml` from this repo to `metadata/` there.
3. Optional but recommended: test the build with F-Droid's tools.
   ```sh
   fdroid readmeta && fdroid lint io.github.stoyanovdenislav.trailkeep && fdroid build -v -l io.github.stoyanovdenislav.trailkeep
   ```
   The easiest way is their Docker image `registry.gitlab.com/fdroid/fdroidserver`.
4. Open a merge request. Reviewers usually ask questions; answer them in the merge request.

**What F-Droid checks:**
- the licence (EPL-1.0) and that every dependency is free software (the `oss` flavour has no Google libraries);
- no trackers or ads;
- no binaries in the source, other than the Gradle wrapper, which they verify.

The store texts and icon come from `fastlane/metadata/android/`. Phone screenshots go in `fastlane/metadata/android/en-US/images/phoneScreenshots/` as 1.png, 2.png and so on. There are none yet; add real ones from a phone.

**Possible anti-feature label:** none expected. The app talks only to the server the user sets up, and map tiles come from OpenStreetMap.
