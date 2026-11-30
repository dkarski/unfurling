# Runtime dependency notices

Run `source scripts/env.sh && python3 scripts/licenses.py` after dependency changes. The generator records resolved release-runtime coordinates and embedded notices, including nested AAR/JAR notices, before shrinking, plus the libyuv BSD supplement in this directory. It writes `app/src/main/res/raw/license_runtime.txt`. This inventory is a superset of the final APK.

MMD 1.0.2 declares Apache-2.0. Its actual packaged resources must be checked separately. Lato uses OFL; Boxicons uses MIT. Full texts and author attribution are available offline in About. LICENSE covers the application code; it does not relicense third-party assets.

The libyuv text was preserved from the upstream LICENSE at https://chromium.googlesource.com/libyuv/libyuv/+/refs/heads/main/LICENSE on 28 November 2026. No private design-system documentation is distributed.

`--offline` restricts the generator to the local Gradle cache. `artifacts.json` records exact artifact hashes and every extracted notice path/hash without local cache paths. Notice bodies are preserved without trimming or newline normalization. A missing embedded notice is never interpreted as absence of license obligations; exact source evidence and packaged resources must be checked separately.
