#!/usr/bin/env python3
"""Regenerate SettingsHelp.java from frontend/src/settings_help.rs.

Edit help strings only in settings_help.rs, then run:

  python3 tools/regen_settings_help.py
  cargo test -p pocket-native --lib -- settings_help_java_matches_catalog
"""

from __future__ import annotations

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
RS = ROOT / "frontend" / "src" / "settings_help.rs"
JAVA = ROOT / "scripts" / "android" / "java" / "com" / "micheleyin" / "apricotnative" / "SettingsHelp.java"


def parse_entries(source: str) -> list[tuple[str, str]]:
    block = source.split("const ENTRIES", 1)[1].split("];", 1)[0]
    pairs = re.findall(
        r'\(\s*\n\s*"([^"]+)",\s*\n\s*"((?:\\.|[^"\\])*)",\s*\n\s*\)',
        block,
    )
    if not pairs:
        raise SystemExit("failed to parse ENTRIES from settings_help.rs")
    return pairs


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
 * Setting blurbs shared with the Rust menu / pause sheet.
 * Source of truth: frontend/src/settings_help.rs. The CATALOG comment must
 * match settings_help::catalog_json() (enforced by a Rust unit test).
 */
final class SettingsHelp {{
    /*
// BEGIN CATALOG
{catalog}// END CATALOG
    */

    private static final Map<String, String> BY_ID = load();

    private SettingsHelp() {{}}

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
    return 0


if __name__ == "__main__":
    sys.exit(main())
