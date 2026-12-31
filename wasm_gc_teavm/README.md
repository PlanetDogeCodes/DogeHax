# WASM-GC build

`gradlew buildWasmGC` compiles the client to `javascript/classes.wasm`.
`scripts/build_all.sh` in the repository root runs that, builds
`eagruntime.js` with the Closure Compiler in `buildtools`, and packs the
single-file HTML from the parts in `parts` and the page in `template`.
The TeaVM fork itself is in `maven`, so Gradle never has to look for it.

`build`, `javascript` and `.gradle` are build output and safe to delete.
