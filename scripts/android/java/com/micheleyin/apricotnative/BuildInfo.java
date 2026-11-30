package com.micheleyin.apricotnative;

/**
 * Versions shown in Settings › About. {@link #CARGO} must match
 * {@code workspace.package.version} in the repo root {@code Cargo.toml}
 * (same value {@code make_apk.sh} stamps into {@code versionName}). The
 * Zakuro engine crates live under {@code engine/} and the recompiler under
 * {@code recompiler/}; both use that workspace version in this tree.
 */
final class BuildInfo {
    /** Apricot Native / workspace crate version (Cargo.toml). */
    static final String CARGO = "0.6.5";
    /**
     * Zakuro engine version this APK runs: the forked {@code zakuro-*} crates
     * in {@code engine/}. Explicit so a pack or companion can name the engine
     * even when the app brand differs.
     */
    static final String ZAKURO_ENGINE = CARGO;
    /** Ahead-of-time recompiler (3dsrecomp fork in {@code recompiler/}). */
    static final String RECOMPILER = CARGO;
    /** Upstream projects this fork started from. */
    static final String ZAKURO_UPSTREAM = "fearkov/zakuro";
    static final String RECOMPILER_UPSTREAM = "fearkov/3dsrecomp";

    private BuildInfo() {}
}
