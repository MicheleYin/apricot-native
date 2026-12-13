#!/usr/bin/env python3
"""Regenerate Copy.java from frontend/src/copy.rs.

Edit help strings only in copy.rs, then run:

  python3 tools/regen_copy.py
  cargo test -p pocket-native --lib -- java_matches_catalog
"""

from __future__ import annotations

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
RS = ROOT / "frontend" / "src" / "copy.rs"
JAVA = ROOT / "scripts" / "android" / "java" / "com" / "micheleyin" / "apricotnative" / "Copy.java"
SWIFT = ROOT / "apple" / "ApricotNative" / "Generated" / "CopyCatalog.swift"


def parse_entries(source: str) -> list[tuple[str, str]]:
    block = source.split("const ENTRIES", 1)[1].split("];", 1)[0]
    raw_pairs = re.findall(
        r'\(\s*\n\s*"([^"]+)",\s*\n\s*"((?:\\.|[^"\\])*)",\s*\n\s*\)',
        block,
    )
    if not raw_pairs:
        raise SystemExit("failed to parse ENTRIES from copy.rs")
    try:
        return [(key, json.loads(f'"{help_text}"')) for key, help_text in raw_pairs]
    except json.JSONDecodeError as error:
        raise SystemExit(f"failed to decode a Rust copy string: {error}") from error


def main() -> int:
    pairs = parse_entries(RS.read_text())

    def j(value: str) -> str:
        return json.dumps(value, ensure_ascii=False)

    catalog_lines = ["{"]
    for index, (key, help_text) in enumerate(pairs):
        comma = "," if index + 1 < len(pairs) else ""
        catalog_lines.append(f"  {j(key)}: {j(help_text)}{comma}")
    catalog_lines.append("}")
    catalog = "\n".join(catalog_lines) + "\n"
    puts = "\n".join(f"        map.put({j(key)}, {j(help_text)});" for key, help_text in pairs)

    java = f"""package com.micheleyin.apricotnative;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * App-wide UI copy shared by Settings, pause, and in-game overlays.
 * Source of truth: frontend/src/copy.rs. The CATALOG comment must
 * match copy::catalog_json() (enforced by a Rust unit test).
 */
final class Copy {{
    /*
// BEGIN CATALOG
{catalog}// END CATALOG
    */

    private static final Map<String, String> BY_ID = load();

    private Copy() {{}}

    private static Map<String, String> load() {{
        Map<String, String> map = new LinkedHashMap<>();
{puts}
        return Collections.unmodifiableMap(map);
    }}

    static String get(String id) {{
        if (id == null || id.isEmpty()) {{
            return BY_ID.getOrDefault("setting.fallback", "");
        }}
        if (id.startsWith("advanced:")) {{
            return advanced(id.substring("advanced:".length()));
        }}
        if (id.startsWith("option:")) {{
            return BY_ID.getOrDefault("option", "");
        }}
        if (id.startsWith("button:")) {{
            return BY_ID.getOrDefault("button", "");
        }}
        String key = id.startsWith("global:") ? id.substring("global:".length()) : id;
        if ("touch-controls".equals(key)) {{
            key = "touch_controls";
        }}
        String help = BY_ID.get(key);
        return help != null ? help : BY_ID.getOrDefault("setting.fallback", "");
    }}

    static String advanced(String key) {{
        String help = BY_ID.get(key);
        return help != null ? help : BY_ID.getOrDefault("advanced.fallback", "");
    }}

    static String getOr(String key, String fallback) {{
        String help = BY_ID.get(key);
        return help != null ? help : (fallback == null ? "" : fallback);
    }}
}}
"""
    JAVA.write_text(java)
    print(f"wrote {JAVA.relative_to(ROOT)} ({len(pairs)} entries)")

    swift_entries = "\n".join(
        f"        {json.dumps(key, ensure_ascii=False)}: {json.dumps(help_text, ensure_ascii=False)},"
        for key, help_text in pairs
    )
    swift = f"""// GENERATED FILE — do not edit.
// Source: frontend/src/copy.rs
// Regenerate: python3 tools/regen_copy.py
//
// Mirror of Android Copy.java / Rust copy::ENTRIES for Apple Settings blurbs.
import Foundation

enum CopyCatalog {{
    private static let byId: [String: String] = [
{swift_entries}
    ]

    static func get(_ id: String?) -> String {{
        guard let id, !id.isEmpty else {{
            return byId["setting.fallback"] ?? ""
        }}
        if id.hasPrefix("advanced:") {{
            return advanced(String(id.dropFirst("advanced:".count)))
        }}
        if id.hasPrefix("option:") {{
            return byId["option"] ?? ""
        }}
        if id.hasPrefix("button:") {{
            return byId["button"] ?? ""
        }}
        var key = id.hasPrefix("global:") ? String(id.dropFirst("global:".count)) : id
        if key == "touch-controls" {{
            key = "touch_controls"
        }}
        return byId[key] ?? byId["setting.fallback"] ?? ""
    }}

    static func advanced(_ key: String) -> String {{
        byId[key] ?? byId["advanced.fallback"] ?? ""
    }}

    static func getOr(_ key: String, fallback: String) -> String {{
        byId[key] ?? fallback
    }}
}}
"""
    SWIFT.parent.mkdir(parents=True, exist_ok=True)
    SWIFT.write_text(swift)
    print(f"wrote {SWIFT.relative_to(ROOT)} ({len(pairs)} entries)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
