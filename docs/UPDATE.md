# Releasing a new Dawak 2.0 build

## Version numbers

`versionCode` is an integer that must go up by at least one on every upload to Play, forever.
`versionName` is what the user sees. They are set in `app/build.gradle.kts`:

    versionCode = 2        // 3, 4, 5 ... never reused, never lowered
    versionName = "2.0"

Rule: a build that goes to anyone - Play or a direct APK - gets its own `versionCode`.

## Keys

- **App-signing key**: held by Google (Play App Signing). It signs what reaches devices and it
  never exists on a build machine.
- **Upload key**: signs the AAB before upload. It is `dawak-2.0.p12`, kept OUTSIDE this
  repository (agent workspace: `/workspace/dawak/keys/`), with its password in
  `/workspace/dawak/keys/pass.txt`. The `.gitignore` refuses `*.p12`, `*.jks`, `*.keystore` and
  `signing*.env`, so the archive can never carry them.
- Certificate of the upload key (SHA-256):
  `74:3F:82:C1:A0:BE:EE:...` - full value printed by `apksigner verify --print-certs`.
- Losing the upload key is recoverable through Play (request an upload-key reset). Losing the
  app-signing key is not, because Google holds it.

## Building

    export JAVA_HOME=<jdk17>
    export ANDROID_HOME=<sdk with platform 36 and build-tools 36.0.0>
    . <path>/signing-2.0.env        # DAWAK_STORE_FILE / PASSWORD / ALIAS
    ./gradlew :app:assembleRelease :app:bundleRelease

Outputs: `app/build/outputs/apk/release/app-release.apk` (direct install) and
`app/build/outputs/bundle/release/app-release.aab` (Play).

Known limit of the current build box (2 GB): R8 and lintVital are killed by the OOM killer, so
the release ships **unshrunk** (`isMinifyEnabled = false`) and lint is detached from
`assembleRelease`. On a machine with 8 GB both can be switched back on:
`isMinifyEnabled = true`, `isShrinkResources = true`, `lint { checkReleaseBuilds = true }`, and
run `./gradlew :app:lintRelease`.

## Shipping a new drug index

1. Replace `app/src/main/assets/drugs.db` with the new database.
2. Add the stable key column if the new file does not have it:

       python3 tools/add_keys.py app/src/main/assets/drugs.db

   (the key is `sha1(en + NUL + ar + NUL + mfr)[:32]`)
3. Bump `DrugIndex.DB_VERSION` in `data/DrugIndex.kt`. That is what makes the app replace its
   copy on the phone; without the bump a device keeps the old index forever.
4. Build. On first launch the new copy is installed atomically (temp file + rename), proven by a
   row count, and the old one is only replaced after that.

## What happens to favourites

Favourites are stored by the product's own key, not by its row number, so re-sorting or
re-numbering the index does not move anyone's stars.

- A product that disappears from the index takes its star with it (the row is dropped on the
  next schema migration; an orphaned key simply never matches).
- Room migrations are real migrations (`UserDatabase.migration`), never destructive. Adding a
  column means: bump `@Database(version = N+1)`, write the migration, add it in `get()`.
- `schemas/` holds the exported schema JSON for every version, so a migration can be tested.

## Before every upload

    ./gradlew :app:testDebugUnitTest     # data, favourites, and one render test per screen
    ./gradlew :app:lintRelease           # on a box with enough memory

## Linking the products that carry no substance

`tools/link_missing_ingredients.py` reads the composition string of every product that has no row
in `drug_ing` and links it to an ingredient the index already carries:

    python3 tools/link_missing_ingredients.py app/src/main/assets/drugs.db

It only tolerates a different salt or a plant part (`DICLOFENAC DIETHYLAMINE` -> `DICLOFENAC
SODIUM`, `ATROPINE SULPHATE` -> `ATROPINE`, `THYME EXTRACT` -> `THYME`). A bare first-word match is
not enough and is not used: it mapped `SODIUM FUSIDATE` to `SODIUM ACETATE` and `MILK FORMULA
STAGE 1` to `MILK THISTLE`. A substance the index does not carry at all (`DOMPERIDONE`,
`NIFUROXAZIDE`, `ACECLOFENAC`, ...) stays unlinked on purpose: its Arabic line would have to be
written, and that text is not invented by a script.

After the run, bump `DrugIndex.DB_VERSION` the same as for any other data change.
