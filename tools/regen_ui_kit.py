#!/usr/bin/env python3
"""Generate Java + Swift UI kit mirrors from shared/ui/kit.json.

Source of truth: shared/ui/kit.json
Consumers:
  scripts/android/.../UiKit.java
  apple/ApricotNative/Generated/UiKit.swift

  python3 tools/regen_ui_kit.py
"""

from __future__ import annotations

import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
KIT = ROOT / "shared" / "ui" / "kit.json"
JAVA = (
    ROOT
    / "scripts"
    / "android"
    / "java"
    / "com"
    / "micheleyin"
    / "apricotnative"
    / "UiKit.java"
)
SWIFT = ROOT / "apple" / "ApricotNative" / "Generated" / "UiKit.swift"


def hex_int(value: str) -> str:
    return f"0xFF{value.upper()}"


def swift_hex(value: str) -> str:
    return f"0x{value.upper()}"


def java_string(value: str) -> str:
    return json.dumps(value, ensure_ascii=False)


def emit_java(kit: dict) -> str:
    spacing = kit["spacing"]
    typ = kit["type"]
    radius = kit["radius"]
    classic = kit["colors"]["classic"]
    chrome = kit["chrome"]
    lines: list[str] = []
    lines.append("package com.micheleyin.apricotnative;")
    lines.append("")
    lines.append("/**")
    lines.append(" * GENERATED FILE — do not edit.")
    lines.append(" * Source: shared/ui/kit.json")
    lines.append(" * Regenerate: python3 tools/regen_ui_kit.py")
    lines.append(" *")
    lines.append(" * Token + label catalog shared with Apple {@code UiKit.swift}.")
    lines.append(" * PocketUi layout helpers stay platform-native; constants come from here.")
    lines.append(" */")
    lines.append("final class UiKit {")
    lines.append("    private UiKit() {}")
    lines.append("")
    lines.append(f"    static final int VERSION = {kit['version']};")
    lines.append("")
    lines.append("    // --- spacing (dp) ---")
    for key, value in spacing.items():
        const = "".join(
            part.upper() if i == 0 else part[:1].upper() + part[1:]
            for i, part in enumerate(_split_ident(key))
        )
        # Prefer PocketUi-style SPACE_1 names for s1..s8
        if key.startswith("s") and key[1:].isdigit():
            const = f"SPACE_{key[1:]}"
        elif key == "gap":
            const = "GAP"
        elif key == "sectionGap":
            const = "SECTION_GAP"
        elif key == "controlMin":
            const = "CONTROL_MIN"
        elif key == "toolbarMin":
            const = "TOOLBAR_MIN"
        elif key == "cardPad":
            const = "CARD_PAD"
        elif key == "listCardPad":
            const = "LIST_CARD_PAD"
        elif key == "pageSideNarrow":
            const = "PAGE_SIDE_NARROW"
        elif key == "pageSide":
            const = "PAGE_SIDE"
        else:
            const = _java_const(key)
        lines.append(f"    static final int {const} = {int(value)};")
    lines.append("")
    lines.append("    // --- type (sp) ---")
    for key, spec in typ.items():
        lines.append(f"    static final float TEXT_{key.upper()} = {float(spec['size'])}f;")
    lines.append("")
    lines.append("    // --- radius (dp) ---")
    for key, value in radius.items():
        lines.append(f"    static final int RADIUS_{key.upper()} = {int(value)};")
    lines.append("")
    lines.append("    // --- classic Orchard Mist ARGB ---")
    for mode in ("light", "dark"):
        prefix = "LIGHT" if mode == "light" else "DARK"
        for role, hexv in classic[mode].items():
            lines.append(
                f"    static final int {prefix}_{_java_const(role)} = {hex_int(hexv)};"
            )
    lines.append("")
    lines.append("    // --- chrome labels ---")
    for key, value in chrome.items():
        lines.append(
            f"    static final String CHROME_{_java_const(key)} = {java_string(value)};"
        )
    lines.append("")
    lines.append("    static final String[] LIBRARY_FILTER_IDS = {")
    lines.append(
        ", ".join(java_string(item["id"]) for item in kit["libraryFilters"]) + "};"
    )
    lines.append("    static final String[] LIBRARY_FILTER_LABELS = {")
    lines.append(
        ", ".join(java_string(item["label"]) for item in kit["libraryFilters"]) + "};"
    )
    lines.append("")
    lines.append("    static final String[] HOME_VIEW_IDS = {")
    lines.append(", ".join(java_string(item["id"]) for item in kit["homeViews"]) + "};")
    lines.append("    static final String[] HOME_VIEW_LABELS = {")
    lines.append(
        ", ".join(java_string(item["label"]) for item in kit["homeViews"]) + "};"
    )
    lines.append("")
    lines.append("    static final String[] BUILDS_TAB_IDS = {")
    lines.append(", ".join(java_string(item["id"]) for item in kit["buildsTabs"]) + "};")
    lines.append("    static final String[] BUILDS_TAB_LABELS = {")
    lines.append(
        ", ".join(java_string(item["label"]) for item in kit["buildsTabs"]) + "};"
    )
    lines.append("")
    lines.append("    static final String[] SETTINGS_SECTION_IDS = {")
    lines.append(
        ", ".join(java_string(item["id"]) for item in kit["settingsSections"]) + "};"
    )
    lines.append("    static final String[] SETTINGS_SECTION_TITLES = {")
    lines.append(
        ", ".join(java_string(item["title"]) for item in kit["settingsSections"]) + "};"
    )
    lines.append("")
    lines.append("    static final String[] GAME_AREA_IDS = {")
    lines.append(", ".join(java_string(item["id"]) for item in kit["gameAreas"]) + "};")
    lines.append("    static final String[] GAME_AREA_TITLES = {")
    lines.append(
        ", ".join(java_string(item["title"]) for item in kit["gameAreas"]) + "};"
    )
    lines.append("")
    lines.append("    static final int SETTINGS_WIDE_DP = "
                 f"{int(kit['breakpoints']['settingsWideDp'])};")
    lines.append("    static final int SETTINGS_SIDEBAR_DP = "
                 f"{int(kit['breakpoints']['settingsSidebarDp'])};")
    lines.append("}")
    lines.append("")
    return "\n".join(lines)


def emit_swift(kit: dict) -> str:
    spacing = kit["spacing"]
    typ = kit["type"]
    radius = kit["radius"]
    classic = kit["colors"]["classic"]
    chrome = kit["chrome"]
    lines: list[str] = []
    lines.append("// GENERATED FILE — do not edit.")
    lines.append("// Source: shared/ui/kit.json")
    lines.append("// Regenerate: python3 tools/regen_ui_kit.py")
    lines.append("//")
    lines.append("// Token + label catalog shared with Android UiKit.java.")
    lines.append("import Foundation")
    lines.append("import SwiftUI")
    lines.append("")
    lines.append("enum UiKit {")
    lines.append(f"    static let version = {kit['version']}")
    lines.append("")
    lines.append("    enum Space {")
    for key, value in spacing.items():
        lines.append(f"        static let {key}: CGFloat = {float(value)}")
    lines.append("    }")
    lines.append("")
    lines.append("    enum TypeSize {")
    for key, spec in typ.items():
        weight = spec["weight"]
        lines.append(
            f"        static let {key} = Font.system(size: {float(spec['size'])}, weight: .{weight})"
        )
    lines.append("    }")
    lines.append("")
    lines.append("    enum Radius {")
    for key, value in radius.items():
        lines.append(f"        static let {key}: CGFloat = {float(value)}")
    lines.append("    }")
    lines.append("")
    lines.append("    enum Classic {")
    for mode in ("light", "dark"):
        lines.append(f"        enum {mode.capitalize()} {{")
        for role, hexv in classic[mode].items():
            lines.append(f"            static let {role} = Color(hex: {swift_hex(hexv)})")
        lines.append("        }")
    lines.append("    }")
    lines.append("")
    lines.append("    enum Chrome {")
    for key, value in chrome.items():
        lines.append(f"        static let {key} = {java_string(value)}")
    lines.append("    }")
    lines.append("")
    lines.append("    struct LibraryFilter: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let label: String")
    lines.append("        let index: Int")
    lines.append("    }")
    lines.append("")
    lines.append("    static let libraryFilters: [LibraryFilter] = [")
    for item in kit["libraryFilters"]:
        lines.append(
            f'        .init(id: {java_string(item["id"])}, label: {java_string(item["label"])}, index: {int(item["index"])}),'
        )
    lines.append("    ]")
    lines.append("")
    lines.append("    struct HomeView: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let label: String")
    lines.append("        let icon: String")
    lines.append("        let sf: String")
    lines.append("    }")
    lines.append("")
    lines.append("    static let homeViews: [HomeView] = [")
    for item in kit["homeViews"]:
        lines.append(
            "        .init("
            f'id: {java_string(item["id"])}, '
            f'label: {java_string(item["label"])}, '
            f'icon: {java_string(item["icon"])}, '
            f'sf: {java_string(item["sf"])}),'
        )
    lines.append("    ]")
    lines.append("")
    lines.append("    struct BuildsTab: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let label: String")
    lines.append("        let index: Int")
    lines.append("    }")
    lines.append("")
    lines.append("    static let buildsTabs: [BuildsTab] = [")
    for item in kit["buildsTabs"]:
        lines.append(
            f'        .init(id: {java_string(item["id"])}, label: {java_string(item["label"])}, index: {int(item["index"])}),'
        )
    lines.append("    ]")
    lines.append("")
    lines.append("    struct SettingsSectionMeta: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let title: String")
    lines.append("        let summary: String")
    lines.append("        let icon: String")
    lines.append("        let sf: String")
    lines.append("    }")
    lines.append("")
    lines.append("    static let settingsSections: [SettingsSectionMeta] = [")
    for item in kit["settingsSections"]:
        lines.append(
            "        .init("
            f'id: {java_string(item["id"])}, '
            f'title: {java_string(item["title"])}, '
            f'summary: {java_string(item["summary"])}, '
            f'icon: {java_string(item["icon"])}, '
            f'sf: {java_string(item["sf"])}),'
        )
    lines.append("    ]")
    lines.append("")
    lines.append("    struct GameAreaMeta: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let title: String")
    lines.append("        let line: String")
    lines.append("        let icon: String")
    lines.append("        let sf: String")
    lines.append("        let quiet: Bool")
    lines.append("    }")
    lines.append("")
    lines.append("    static let gameAreas: [GameAreaMeta] = [")
    for item in kit["gameAreas"]:
        quiet = "true" if item["quiet"] else "false"
        lines.append(
            "        .init("
            f'id: {java_string(item["id"])}, '
            f'title: {java_string(item["title"])}, '
            f'line: {java_string(item["line"])}, '
            f'icon: {java_string(item["icon"])}, '
            f'sf: {java_string(item["sf"])}, '
            f"quiet: {quiet}),"
        )
    lines.append("    ]")
    lines.append("")
    lines.append("    enum Icon {")
    for item in kit["icons"]:
        lines.append(
            f'        static let {_swift_ident(item["id"])} = (android: {java_string(item["android"])}, sf: {java_string(item["sf"])})'
        )
    lines.append("    }")
    lines.append("")
    lines.append("    enum Breakpoint {")
    for key, value in kit["breakpoints"].items():
        lines.append(f"        static let {key}: CGFloat = {float(value)}")
    lines.append("    }")
    lines.append("")
    lines.append("    enum ButtonKind: String, CaseIterable, Identifiable {")
    for item in kit["buttonKinds"]:
        lines.append(f'        case {item["id"]}')
    lines.append("        var id: String { rawValue }")
    lines.append("    }")
    lines.append("")
    lines.append("    enum Component: String, CaseIterable, Identifiable {")
    for item in kit["components"]:
        lines.append(f'        case {item["id"]}')
    lines.append("        var id: String { rawValue }")
    lines.append("        var javaName: String {")
    lines.append("            switch self {")
    for item in kit["components"]:
        lines.append(f'            case .{item["id"]}: return {java_string(item["java"])}')
    lines.append("            }")
    lines.append("        }")
    lines.append("        var swiftName: String {")
    lines.append("            switch self {")
    for item in kit["components"]:
        lines.append(f'            case .{item["id"]}: return {java_string(item["swift"])}')
    lines.append("            }")
    lines.append("        }")
    lines.append("    }")
    lines.append("}")
    lines.append("")
    return "\n".join(lines)


def _split_ident(key: str) -> list[str]:
    out: list[str] = []
    current = ""
    for ch in key:
        if ch.isupper() and current:
            out.append(current)
            current = ch.lower()
        else:
            current += ch
    if current:
        out.append(current)
    return out


def _java_const(key: str) -> str:
    parts: list[str] = []
    current = ""
    for ch in key:
        if ch.isupper() and current:
            parts.append(current.upper())
            current = ch
        elif ch == "-" or ch == "_":
            if current:
                parts.append(current.upper())
            current = ""
        else:
            current += ch
    if current:
        parts.append(current.upper())
    return "_".join(parts)


def _swift_ident(key: str) -> str:
    cleaned = key.replace("-", "_")
    if cleaned in {"build", "repeat", "default", "extension"}:
        return cleaned
    return cleaned


def main() -> int:
    kit = json.loads(KIT.read_text())
    JAVA.parent.mkdir(parents=True, exist_ok=True)
    SWIFT.parent.mkdir(parents=True, exist_ok=True)
    JAVA.write_text(emit_java(kit))
    SWIFT.write_text(emit_swift(kit))
    print(f"wrote {JAVA.relative_to(ROOT)}")
    print(f"wrote {SWIFT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
