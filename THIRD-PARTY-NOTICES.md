# Third-party notices

Yixiang (弈象) bundles and/or links the following third-party works. The application
itself is distributed under GPL-3.0-or-later (see `LICENSE`).

## Pikafish 2026-09-06 — GNU GPL v3.0

- Project: <https://github.com/official-pikafish/Pikafish>
- Release / source tag: `Pikafish-2026-09-06`.
- Engine binary: built from that source in CI (`.github/workflows/engine.yml`) with
  Android NDK r28c, `ARCH=armv8 COMP=ndk`, static PIE, 16 KB page alignment
  (`-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`), version string patched to
  the release tag, then `llvm-strip --strip-all`. It is committed at
  `engine/bin/arm64-v8a/libpikafish_engine.so` (SHA-256
  `3cf54d2f4603104b23070d7a7f0b2ea425c22bb2dd71a19288faae140dce719f`) and installed to
  `app/src/main/jniLibs/arm64-v8a/libpikafish_engine.so` by `scripts/fetch_engine.sh`.
  The app executes it as a separate process and speaks UCI over pipes.
- NNUE weights: `pikafish.nnue` from the official release archive
  `Pikafish.2026-09-06.7z` (archive SHA-256
  `41952bbfe2520faceb5902c69e6ab4845cc999841d2b49a95cc1be7867a25e5b`), shipped as
  `app/src/main/assets/pikafish/pikafish.nnue` (SHA-256
  `7d13d73569a9b571ba0eb20cf1596247bc2a42738967e61afef6482b231e900e`).
- License text: `third_party/licenses/Pikafish-Copying.txt` (copied into the APK under
  `assets/licenses/`).
- Pikafish is built on Stockfish; see `third_party/licenses/Pikafish-AUTHORS.txt`.

### NNUE weights license

`pikafish.nnue` is covered by the Pikafish NNUE License
(`third_party/licenses/Pikafish-NNUE-License.md`): only for legal use, no commercial use
without permission.

## LXGW WenKai (霞鹜文楷) — SIL Open Font License 1.1

- Project: <https://github.com/lxgw/LxgwWenKai>
- The app embeds a subset (display glyphs only) renamed **Yixiang Kai Subset**
  (`app/src/main/res/font/yixiang_kai_subset.ttf`), as required for modified versions
  under the OFL's Reserved Font Name terms.
- License text: `third_party/licenses/LXGW-WenKai-OFL.txt`.

## Miuix 0.9.5-rc02 — Apache-2.0

- Project: <https://github.com/compose-miuix-ui/miuix>
- Used as the Compose UI component library (`miuix-ui`, `miuix-preference`,
  `miuix-icons`, `miuix-nav`, `miuix-glass`).

## Jetpack Compose / Kotlin / AndroidX — Apache-2.0

- AndroidX and Jetpack Compose libraries, Kotlin standard library and runtime.
