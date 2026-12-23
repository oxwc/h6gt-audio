# Contributing

Pull requests and issues are welcome.

## Build locally

Requires the Android SDK with `build-tools/36.0.0` and `platforms/android-34` (including `optional/android.car.jar`). `debug.keystore` is committed so local and CI builds sign identically.

```sh
KEYSTORE="$PWD/debug.keystore" ./build.sh
# output: build/out/dts-persist.apk
```

## Guidelines

- Keep one change per branch with short, clear commit messages (`area: what changed and why`).
- Do not commit built APKs or local vehicle dumps.
- When changing user-visible behaviour, bump `versionCode` and `versionName` in `AndroidManifest.xml` and update `README.md` (and the in-app help text if relevant).
- CI must pass before merge. Every PR produces a built APK artifact to test on a parked head unit.

## Releases

Push a `v*` tag and the release workflow builds and publishes `dts-persist-<tag>.apk`.

## Licence

MIT. By contributing, you agree your contribution is released under the same terms.
