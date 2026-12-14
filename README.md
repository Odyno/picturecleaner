# Picture Cleaner

An Android app that finds the flood of forwarded junk in your messenger folders,
such as "Good morning" greeting cards, AI-generated art, memes, flyers and
screenshots, and lets you delete it in one go. Real photos may be selected by
mistake, so review the quarantine before deleting anything.

Everything runs on the phone. The app has no internet permission and sends
nothing anywhere.

## How it works

1. **Check.** The app scans the media folders of WhatsApp, Viber, Telegram and
   ChatGPT. Readable supported images and videos are scored with an on-device
   [PE-Core-T](https://huggingface.co/timm/PE-Core-T-16-384) image encoder.
   Videos are judged by up to three representative frames.
2. **Score.** The first scores come from zero-shot classification against
   text prompts ("a greeting card with flowers and text", "a photo taken with
   a smartphone camera", "a screenshot of a chat", …). Document prompts count
   toward the junk score only when that option is enabled.
3. **Quarantine.** Candidates above a threshold you choose are moved to
   `Pictures/PictureCleaner`. They show up in your gallery as an album, and
   the original path of every file is remembered. Enabled WhatsApp locked-chat
   media uses a separate hidden quarantine instead.
4. **Review.** You put back anything that isn't junk with one tap, and it
   returns to its original folder.
5. **Delete.** Eligible files left in quarantine are deleted permanently.
   Files that cannot be classified are not deleted.
6. **Learn.** Every delete counts as a "junk" example and every restore as a
   "keep" example. A small logistic regression on top of the stored image
   embeddings is retrained on the phone after decisions, and scores are
   recalculated. It activates after at least 10 user decisions in each class.
   Random photos from `DCIM/Camera` serve as supporting "keep" examples.

You can also mark files as junk straight from your gallery: select them, tap
**Share → Move to trash (Picture Cleaner)**. They go to quarantine and the model
learns from them.

### Scan scope and review

- `DCIM/Camera` and screenshot folders are not scanned for candidates. Camera
  photos may be used as "keep" examples; media from these folders can still be
  moved if you explicitly share it with the app. Screenshots in scanned
  messenger folders can also be candidates.
- WhatsApp **locked chats** (`Private`) and media **you sent** (`Sent`) are
  excluded in every WhatsApp section unless you turn on their switches. Files
  from locked chats then go to a hidden quarantine that the Gallery never shows.
  The locked chats switch appears only when the phone has locked chat media
  (WhatsApp and WhatsApp Business; other messengers keep it in app-private storage).
- Nothing is deleted without your review. The quarantine is always in between.

## Requirements

- Android 11 or newer, arm64 (practically every phone from the last years)
- "All files access" permission: WhatsApp media lives in `Android/media`,
  and moving or deleting it is impossible without this permission
- About 100 MB of storage for the app (the image model alone is about 32 MB)

Languages: English, Italian, Russian, German. The app follows your phone's language and
falls back to English.

## Things to know

- **Deletion is permanent.** It bypasses the Samsung or Google recycle bin.
- Once a WhatsApp file is deleted, the image in the chat shows as unavailable,
  the same as when you delete it with any other app.
- The default threshold of 0.8 is provisional for PE-Core-T. An earlier small
  public evaluation was not representative; its dataset and results are not
  included here. It does not establish parity with the old model. Review
  candidates carefully; real-phone performance is unmeasured.
- Upgrading from the old model resets prior learning and invalidates old scores.
  Available files and review states are retained. Tap **Check files** to rescore
  and retry unavailable files; old scores are never used to select candidates.
  Quarantined files that cannot be classified can be restored. Their keep
  decisions are saved for learning after a successful retry; deletion remains
  blocked until classification succeeds. Entries missing from both quarantine
  and their original path are removed during synchronization, including when
  a storage location is temporarily unavailable. The removed entry and its
  review state cannot be retried through that entry.
- The scanned folders are fixed in `files/Sources.kt`.

## Building

There are no prebuilt APKs. Build it yourself with JDK 17 and the Android SDK
(platform 34, build-tools 34). Android Studio is not required.

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
export JAVA_HOME=/path/to/jdk-17
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The model files are included in the source tree, so torch is not needed for building.

### Build and test with Docker

Docker Engine and Compose can run the build without installing a JDK or Android
SDK on the host. On Windows, run these commands from WSL in the repository
directory. Set the container's user and group IDs to your own so generated files
are not owned by root:

```bash
DOCKER_UID="$(id -u)" DOCKER_GID="$(id -g)" docker compose run --rm android-test
```

If your WSL user requires `sudo` to access Docker, use:

```bash
sudo DOCKER_UID="$(id -u)" DOCKER_GID="$(id -g)" docker compose run --rm android-test
```

The service runs JVM tests, Android lint, builds the debug APK, and compiles the
instrumented tests. The Gradle cache stays in a Docker-managed volume on Linux.
The APK and reports are written under `app/build/`. The first run downloads the
image, Gradle and dependencies. Builds on a Windows-mounted WSL filesystem can
still be slower than builds in the WSL filesystem.

An existing `local.properties` with `sdk.dir` pointing to a host SDK overrides
the container SDK path; temporarily move that file aside before using Compose,
or set `sdk.dir=/gradle/sdk` while running in the container. Restore the
original setting before building on the host.

To also run instrumented tests, use the `instrumented` profile. It starts an
Android 14 emulator, waits for it to boot, connects ADB, and runs the JVM tests,
lint, APK build and `connectedDebugAndroidTest`:

```bash
DOCKER_UID="$(id -u)" DOCKER_GID="$(id -g)" docker compose --profile instrumented run --rm android-connected
```

The emulator needs hardware virtualization and access to `/dev/kvm` in WSL. Its
screen is available locally at `http://localhost:6081`; set `EMULATOR_WEB_PORT`
to select another port. The emulator remains running after the tests; stop it
when finished:

```bash
docker compose --profile instrumented stop emulator
```

The emulator runs in a separate container. Its Android system and data are test
data, and it does not have the host's personal photo folders mounted. On an
x86_64 host the Android system must support ARM translation for the app's
arm64-only APK; a compatible real arm64 device is still needed for
device-specific validation.

### Model assets

The bundled image encoder (`clip_visual.onnx`) and prompt embeddings
(`clip_text.json`) were generated together from the pinned PE-Core-T checkpoint.
The source prompts are recorded in `calibration/prompts.json`. Input is
384×384 RGB, resized by squashing and normalized with mean and standard
deviation 0.5.

To regenerate and check both assets on a CPU using Docker, run from the project
root (on Windows, use WSL):

```bash
docker build -t picturecleaner-model-export -f calibration/Dockerfile .
mkdir -p calibration/out/export
docker run --rm --user "$(id -u):$(id -g)" -e HF_HOME=/tmp/huggingface \
  -v "$PWD:/work:ro" -v "$PWD/calibration/out/export:/output" \
  picturecleaner-model-export /output --compare-assets /work/app/src/main/assets
```

The output directory must be empty. The pinned public checkpoint is downloaded
into the temporary container cache (about 278 MB) and its SHA-256 is checked.
If a TLS-inspecting proxy requires the system CA, add
`--secret id=ca,src=/etc/ssl/certs/ca-certificates.crt` to `docker build`.
For the export command, mount that CA read-only and set `REQUESTS_CA_BUNDLE`
to its container path; `HF_HUB_DISABLE_XET=1` selects regular HTTPS downloads
when the proxy cannot reach Xet. The certificate is not baked into the image.
The exporter validates prompt lengths and embeddings and compares PyTorch with
ONNX on synthetic inputs. `--compare-assets` additionally checks numerical
parity with the bundled pair; omit it after deliberately changing the prompts.
These checks do not measure classification quality on real photos. Review the
results before replacing **both** assets in `app/src/main/assets`; the command
never changes them automatically. Export tooling is not needed to build the app.

## Project layout

| Path | What |
|---|---|
| `app/.../classify/` | ONNX inference (`ClipClassifier`), zero-shot (`ClipScorer`), on-device learning (`LogisticRegression`, `Ranker`, `Scoring`) |
| `app/.../files/` | Scanned and excluded folders (`Sources`), moving, restoring and deleting (`Quarantine`) |
| `app/.../data/` | Room database: files with scores and embeddings, and your decisions (`labels`) |
| `app/.../ui/`, `MainActivity`, `ShareActivity` | Jetpack Compose UI, the "Share → trash" entry point |
| `calibration/` | Source prompts, Docker export tool and export tests |

## License

The **code** in this repository is under the [MIT License](LICENSE).

The **model files** are derived from Meta's
[PE-Core-T](https://huggingface.co/facebook/PE-Core-T16-384), using the
[OpenCLIP remapping](https://huggingface.co/timm/PE-Core-T-16-384), and are
licensed under [Apache 2.0](LICENSE-MODEL). The visual encoder was converted
to ONNX and the text encoder was used to generate prompt embeddings; neither
was fine-tuned. Revisions and attribution are in
[`NOTICE-MODEL`](app/src/main/assets/NOTICE-MODEL), also bundled with the APK.
Git history contains the former research-restricted Apple model.
