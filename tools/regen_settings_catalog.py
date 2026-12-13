#!/usr/bin/env python3
"""Generate device-settings catalogs from shared/ui/settings.json.

  python3 tools/regen_settings_catalog.py

Outputs:
  scripts/android/.../DeviceSettingsCatalog.java  (PageModels.deviceSettings binder)
  apple/ApricotNative/Generated/SettingsCatalogData.swift
"""

from __future__ import annotations

import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / "shared" / "ui" / "settings.json"
JAVA = (
    ROOT
    / "scripts"
    / "android"
    / "java"
    / "com"
    / "micheleyin"
    / "apricotnative"
    / "DeviceSettingsCatalog.java"
)
SWIFT = ROOT / "apple" / "ApricotNative" / "Generated" / "SettingsCatalogData.swift"


def j(value: str) -> str:
    return json.dumps(value, ensure_ascii=False)


def include_platform(item: dict, platform: str) -> bool:
    platforms = item.get("platforms")
    if not platforms:
        return True
    return platform in platforms


def when_java(item: dict) -> str | None:
    when = item.get("when") or []
    parts = []
    for flag in when:
        if flag == "vulkan":
            parts.append("values.vulkanAvailable")
        elif flag == "gpuDriversMany":
            parts.append("values.gpuDriverChoices.size() > 1")
        elif flag == "smoothOn":
            parts.append("smoothOn")
        elif flag == "secondDisplay":
            parts.append("values.secondDisplayAvailable")
        else:
            raise SystemExit(f"unknown when flag: {flag}")
    if not parts:
        return None
    return " && ".join(parts)


def enabled_java(item: dict) -> str:
    flag = item.get("enabledWhen")
    if flag is None:
        return "true"
    if flag == "secondDisplay":
        return "values.secondDisplayAvailable"
    if flag == "advancedOverride":
        return "advancedOverride"
    if flag == "popupsOn":
        return "popupsOn"
    raise SystemExit(f"unknown enabledWhen: {flag}")


def value_java(item: dict) -> str:
    value = item.get("value")
    if value is None:
        return '""'
    kind = value["type"]
    key = value.get("key", "")
    if kind == "field":
        return f"values.{key}"
    if kind == "boolField":
        return f'(values.{key} ? "true" : "false")'
    if kind == "serialized":
        return f'values.settingValue({j(key)})'
    if kind == "serializedDefault":
        default = value.get("default", "")
        return (
            f'(values.settingValue({j(key)}).isEmpty() ? {j(default)} '
            f': values.settingValue({j(key)}))'
        )
    if kind == "serializedDefaultOn":
        return (
            f'(values.settingValue({j(key)}).isEmpty() ? "true" '
            f': values.settingValue({j(key)}))'
        )
    if kind == "serializedBoolDefaultOn":
        return f'!"false".equalsIgnoreCase(values.settingValue({j(key)})) ? "true" : "false"'
    if kind == "serializedBoolDefaultOff":
        return f'"true".equalsIgnoreCase(values.settingValue({j(key)})) ? "true" : "false"'
    if kind == "touchControls":
        return "PageModels.touchControlsValue(values.touchControls)"
    raise SystemExit(f"unknown value type: {kind}")


def description_java(item: dict) -> str:
    if "descriptionBind" in item:
        bind = item["descriptionBind"]
        mapping = {
            "hiddenGamesSummary": "values.hiddenGamesSummary",
            "storageSummary": "values.storageSummary",
            "originalsSummary": "values.originalsSummary",
            "storageUsageSummary": "values.storageUsageSummary",
            "bottomScreenHelp": "bottomHelp",
            "screensHelp": "screensHelp",
            "pausedMenuHelp": "pausedMenuHelp",
            "advancedResetHelp": "advancedResetHelp",
            "consoleNameHelp": "consoleNameHelp",
            "consoleKeysStatus": "values.consoleKeysStatus",
            "themeHelp": "themeHelp",
            "aboutAppBody": "aboutAppBody",
            "aboutZakuroBody": "aboutZakuroBody",
            "aboutRecompilerBody": "aboutRecompilerBody",
            "aboutBaseBody": "aboutBaseBody",
        }
        if bind not in mapping:
            raise SystemExit(f"unknown descriptionBind: {bind}")
        return mapping[bind]
    if "copy" in item:
        return f'Copy.get({j(item["copy"])})'
    if "description" in item:
        return j(item["description"])
    return '""'


def title_java(item: dict) -> str:
    if "titleBind" in item:
        bind = item["titleBind"]
        mapping = {
            "aboutAppTitle": "aboutAppTitle",
            "aboutZakuroTitle": "aboutZakuroTitle",
            "aboutRecompilerTitle": "aboutRecompilerTitle",
            "aboutBaseTitle": "aboutBaseTitle",
        }
        if bind not in mapping:
            raise SystemExit(f"unknown titleBind: {bind}")
        return mapping[bind]
    return j(item["title"])


def choices_java(item: dict) -> str:
    if item.get("choicesBind") == "gpuDriverChoices":
        return "values.gpuDriverChoices"
    if item.get("choicesBind") == "homeViews":
        return "homeViewChoices"
    choices = item.get("choices") or []
    parts = []
    for choice in choices:
        parts.append(j(choice["label"]))
        parts.append(j(choice["value"]))
    return "PageModels.choices(" + ", ".join(parts) + ")"


def emit_item_java(item: dict, catalog: dict) -> list[str]:
    lines: list[str] = []
    kind = item["kind"]
    if kind == "expand":
        expand = item.get("expand")
        if expand == "advanced":
            lines.append("            for (String key : PageModels.ADVANCED_SETTING_KEYS) {")
            lines.append('                String id = "advanced:" + key;')
            lines.append("                String label = ADVANCED_LABELS.get(key);")
            lines.append("                if (label == null) continue;")
            lines.append("                String value = values.settingValue(id);")
            lines.append("                java.util.List<PageModels.Choice> choices;")
            lines.append('                if ("frame_skip".equals(key)) {')
            lines.append('                    if (value.isEmpty()) value = "3";')
            lines.append(
                '                    choices = PageModels.choices("Off", "0", "Up to 1", "1", '
                '"Up to 2", "2", "Up to 3", "3");'
            )
            lines.append("                } else {")
            lines.append("                    if (value.isEmpty()) {")
            lines.append(
                '                        value = ("new3ds".equals(key) || "third_core".equals(key)) '
                '? "true" : "false";'
            )
            lines.append("                    }")
            lines.append(
                '                    choices = PageModels.choices("Off", "false", "On", "true");'
            )
            lines.append("                }")
            lines.append(
                "                items.add(new PageModels.Setting(id, label, Copy.advanced(key),"
            )
            lines.append(
                '                        "advanced " + key.replace(\'_\', \' \') + " speed hack new 3ds",'
            )
            lines.append("                        value, choices, true, false));")
            lines.append("            }")
            return lines
        if expand == "faceButtons":
            lines.append("            for (String name : FACE_BUTTONS) {")
            lines.append(
                '                items.add(new PageModels.Setting("button:" + name, "3DS " + name,'
            )
            lines.append(
                '                        "Default handheld mapping for the 3DS " + name'
            )
            lines.append(
                '                                + " button. Individual games can override it.",'
            )
            lines.append(
                '                        "3ds " + name + " button mapping controller input",'
            )
            lines.append('                        values.settingValue("button:" + name),')
            lines.append(
                '                        PageModels.choices("Default", "default", "A", "A", "B", "B", '
                '"X", "X", "Y", "Y", "L", "L", "R", "R", "L2 / ZL", "L2", "R2 / ZR", "R2", '
                '"Select", "Select", "Start", "Start", "Off", "Off"),'
            )
            lines.append("                        true, false));")
            lines.append("            }")
            return lines
        raise SystemExit(f"unknown expand: {expand}")

    if not include_platform(item, "android"):
        return lines

    cond = when_java(item)
    indent = "            "
    if cond:
        lines.append(f"{indent}if ({cond}) {{")
        indent = "                "

    search = j(item.get("search", ""))
    title = title_java(item)
    desc = description_java(item)
    enabled = enabled_java(item)

    if kind == "subsection":
        lines.append(
            f"{indent}items.add(new PageModels.Subsection({j(item['id'])}, {title}, {desc}, {search}));"
        )
    elif kind == "info":
        lines.append(
            f"{indent}items.add(new PageModels.Info({j(item['id'])}, {title}, {desc}, {search}));"
        )
    elif kind == "action":
        lines.append(
            f"{indent}items.add(new PageModels.Action({j(item['id'])}, {title}, {desc}, {search}, {enabled}));"
        )
    elif kind == "setting":
        value = value_java(item)
        choices = choices_java(item)
        lines.append(
            f"{indent}items.add(new PageModels.Setting({j(item['id'])}, {title}, {desc}, {search},"
        )
        lines.append(f"{indent}        {value}, {choices}, {enabled}, false));")
    else:
        raise SystemExit(f"unknown kind: {kind}")

    if cond:
        lines.append("            }")
    return lines


def emit_java(catalog: dict) -> str:
    lines: list[str] = []
    lines.append("package com.micheleyin.apricotnative;")
    lines.append("")
    lines.append("import java.util.ArrayList;")
    lines.append("import java.util.Collections;")
    lines.append("import java.util.LinkedHashMap;")
    lines.append("import java.util.List;")
    lines.append("import java.util.Map;")
    lines.append("")
    lines.append("/**")
    lines.append(" * GENERATED FILE — do not edit.")
    lines.append(" * Source: shared/ui/settings.json")
    lines.append(" * Regenerate: python3 tools/regen_settings_catalog.py")
    lines.append(" *")
    lines.append(" * Binds host {@link PageModels.DeviceValues} into Settings sections.")
    lines.append(" */")
    lines.append("final class DeviceSettingsCatalog {")
    lines.append("    private DeviceSettingsCatalog() {}")
    lines.append("")
    lines.append("    private static final Map<String, String> ADVANCED_LABELS = advancedLabels();")
    lines.append("    private static final String[] FACE_BUTTONS = {")
    lines.append(
        "            "
        + ", ".join(j(name) for name in catalog["faceButtons"])
        + "};"
    )
    lines.append("")
    lines.append("    private static Map<String, String> advancedLabels() {")
    lines.append("        Map<String, String> labels = new LinkedHashMap<>();")
    for key, label in catalog["advancedLabels"].items():
        lines.append(f"        labels.put({j(key)}, {j(label)});")
    lines.append("        return Collections.unmodifiableMap(labels);")
    lines.append("    }")
    lines.append("")
    lines.append(
        "    static List<PageModels.Section> bind(PageModels.DeviceValues values, String appVersion) {"
    )
    lines.append(
        "        String pocket = appVersion == null || appVersion.isEmpty() "
        "? BuildInfo.CARGO : appVersion;"
    )
    lines.append("        List<PageModels.Section> sections = new ArrayList<>();")
    lines.append(
        '        boolean advancedOverride = "true".equalsIgnoreCase('
        'values.settingValue("advanced_override"));'
    )
    lines.append(
        '        boolean popupsOn = !"false".equalsIgnoreCase(values.settingValue("popups_on"));'
    )
    lines.append(
        '        boolean smoothOn = "true".equalsIgnoreCase(values.settingValue("smooth_experience"));'
    )
    lines.append(
        '        String themeKey = ThemeIds.known(values.settingValue("launcher_theme"));'
    )
    lines.append(
        '        String themeHelp = ThemeIds.name(themeKey) + " · " + Copy.get("app.theme");'
    )
    lines.append(
        "        String bottomHelp = !values.secondDisplayAvailable"
    )
    lines.append(
        '                ? Copy.get("bottom-screen.unavailable")'
    )
    lines.append(
        "                : (values.bottomScreen"
    )
    lines.append(
        '                        ? Copy.get("bottom-screen.on")'
    )
    lines.append(
        '                        : Copy.get("bottom-screen.off"));'
    )
    lines.append(
        "        String screensHelp = values.secondDisplayAvailable"
    )
    lines.append(
        '                ? Copy.get("screens") : Copy.get("screens.unavailable");'
    )
    lines.append(
        "        String pausedMenuHelp = values.secondDisplayAvailable"
    )
    lines.append(
        '                ? Copy.get("paused-menu-screen")'
    )
    lines.append(
        '                : Copy.get("paused-menu-screen.unavailable");'
    )
    lines.append(
        "        String advancedResetHelp = advancedOverride"
    )
    lines.append(
        '                ? Copy.get("advanced.reset.on") : Copy.get("advanced.reset.off");'
    )
    lines.append(
        '        String consoleNameHelp = values.settingValue("name").isEmpty()'
    )
    lines.append(
        '                ? Copy.get("name.empty")'
    )
    lines.append(
        '                : "Current name: " + values.settingValue("name");'
    )
    lines.append(
        '        String aboutAppTitle = "Apricot Native " + pocket;'
    )
    lines.append(
        '        String aboutAppBody = Copy.get("about.app") + " Fork line " + BuildInfo.CARGO'
    )
    lines.append(
        '                + ", based on Pocket Native " + BuildInfo.POCKET_NATIVE_BASE + ".";'
    )
    lines.append(
        '        String aboutZakuroTitle = "Zakuro host " + BuildInfo.ZAKURO_ENGINE;'
    )
    lines.append(
        '        String aboutZakuroBody = Copy.get("about.zakuro") + " Upstream: "'
    )
    lines.append(
        "                + BuildInfo.ZAKURO_UPSTREAM + \".\";"
    )
    lines.append(
        '        String aboutRecompilerTitle = "3dsrecomp " + BuildInfo.RECOMPILER;'
    )
    lines.append(
        '        String aboutRecompilerBody = Copy.get("about.recompiler") + " Upstream: "'
    )
    lines.append(
        "                + BuildInfo.RECOMPILER_UPSTREAM + \".\";"
    )
    lines.append(
        '        String aboutBaseTitle = "Pocket Native " + BuildInfo.POCKET_NATIVE_BASE;'
    )
    lines.append(
        '        String aboutBaseBody = Copy.get("about.base") + " Base line "'
    )
    lines.append(
        "                + BuildInfo.POCKET_NATIVE_BASE + \".\";"
    )
    lines.append("        List<PageModels.Choice> homeViewChoices = new ArrayList<>();")
    lines.append("        for (int i = 0; i < HomeViews.COUNT; i++) {")
    lines.append(
        "            homeViewChoices.add(new PageModels.Choice(HomeViews.label(i), HomeViews.key(i)));"
    )
    lines.append("        }")
    lines.append("")

    for section in catalog["sections"]:
        lines.append(f"        {{ // section {section['id']}")
        lines.append("            List<PageModels.Item> items = new ArrayList<>();")
        for item in section["items"]:
            lines.extend(emit_item_java(item, catalog))

        # section header
        if section["id"] == "display":
            lines.append(
                '            String screensIcon = values.secondDisplayAvailable '
                '? "companion" : "screen-landscape";'
            )
            lines.append(
                "            String screensSummary = values.secondDisplayAvailable"
            )
            lines.append(
                '                    ? Copy.get("display.section_summary.dual")'
            )
            lines.append(
                '                    : Copy.get("display.section_summary.single");'
            )
            lines.append(
                f'            sections.add(new PageModels.Section({j(section["id"])}, '
                f'{j(section["title"])}, screensIcon, screensSummary, items));'
            )
        else:
            summary = (
                f'Copy.get({j(section["summaryCopy"])})'
                if section.get("summaryCopy")
                else j(section.get("summary", ""))
            )
            lines.append(
                f'            sections.add(new PageModels.Section({j(section["id"])}, '
                f'{j(section["title"])}, {j(section["icon"])}, {summary}, items));'
            )
        lines.append("        }")
        lines.append("")

    lines.append("        return Collections.unmodifiableList(sections);")
    lines.append("    }")
    lines.append("}")
    lines.append("")
    return "\n".join(lines)


def emit_swift(catalog: dict) -> str:
    lines: list[str] = []
    lines.append("// GENERATED FILE — do not edit.")
    lines.append("// Source: shared/ui/settings.json")
    lines.append("// Regenerate: python3 tools/regen_settings_catalog.py")
    lines.append("import Foundation")
    lines.append("")
    lines.append("enum SettingsCatalogData {")
    lines.append(f"    static let version = {catalog['version']}")
    lines.append("")
    lines.append("    struct Choice: Hashable {")
    lines.append("        let label: String")
    lines.append("        let value: String")
    lines.append("    }")
    lines.append("")
    lines.append("    enum Kind: String {")
    lines.append("        case subsection, info, action, setting, expand")
    lines.append("    }")
    lines.append("")
    lines.append("    struct Item: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let kind: Kind")
    lines.append("        let title: String")
    lines.append("        let copyKey: String?")
    lines.append("        let description: String")
    lines.append("        let search: String")
    lines.append("        let choices: [Choice]")
    lines.append("        let valueKey: String?")
    lines.append("        let platforms: [String]")
    lines.append("        let whenFlags: [String]")
    lines.append("        let expand: String?")
    lines.append("    }")
    lines.append("")
    lines.append("    struct Section: Identifiable, Hashable {")
    lines.append("        let id: String")
    lines.append("        let title: String")
    lines.append("        let icon: String")
    lines.append("        let summary: String")
    lines.append("        let summaryCopy: String?")
    lines.append("        let items: [Item]")
    lines.append("    }")
    lines.append("")
    lines.append("    static let advancedLabels: [String: String] = [")
    for key, label in catalog["advancedLabels"].items():
        lines.append(f"        {j(key)}: {j(label)},")
    lines.append("    ]")
    lines.append("")
    lines.append("    static let advancedKeys: [String] = [")
    for key in catalog["advancedKeys"]:
        lines.append(f"        {j(key)},")
    lines.append("    ]")
    lines.append("")
    lines.append("    static let faceButtons: [String] = [")
    for name in catalog["faceButtons"]:
        lines.append(f"        {j(name)},")
    lines.append("    ]")
    lines.append("")
    lines.append("    static let sections: [Section] = [")
    for section in catalog["sections"]:
        lines.append("        .init(")
        lines.append(f"            id: {j(section['id'])},")
        lines.append(f"            title: {j(section['title'])},")
        lines.append(f"            icon: {j(section['icon'])},")
        lines.append(f"            summary: {j(section.get('summary') or '')},")
        sc = section.get("summaryCopy")
        lines.append(
            f"            summaryCopy: {('Optional(' + j(sc) + ')') if sc else 'nil'},"
        )
        lines.append("            items: [")
        for item in section["items"]:
            if not include_platform(item, "apple") and item.get("platforms"):
                # still include metadata but mark platforms
                pass
            choices = item.get("choices") or []
            choice_lit = ", ".join(
                f'.init(label: {j(c["label"])}, value: {j(c["value"])})' for c in choices
            )
            copy_key = item.get("copy")
            value = item.get("value") or {}
            value_key = value.get("key")
            platforms = item.get("platforms") or ["android", "apple"]
            when = item.get("when") or []
            lines.append("                .init(")
            lines.append(f"                    id: {j(item['id'])},")
            lines.append(f"                    kind: .{item['kind']},")
            lines.append(f"                    title: {j(item['title'])},")
            lines.append(
                f"                    copyKey: {('Optional(' + j(copy_key) + ')') if copy_key else 'nil'},"
            )
            lines.append(f"                    description: {j(item.get('description') or '')},")
            lines.append(f"                    search: {j(item.get('search') or '')},")
            lines.append(f"                    choices: [{choice_lit}],")
            lines.append(
                f"                    valueKey: {('Optional(' + j(value_key) + ')') if value_key else 'nil'},"
            )
            lines.append(
                "                    platforms: ["
                + ", ".join(j(p) for p in platforms)
                + "],"
            )
            lines.append(
                "                    whenFlags: ["
                + ", ".join(j(w) for w in when)
                + "],"
            )
            expand = item.get("expand")
            lines.append(
                f"                    expand: {('Optional(' + j(expand) + ')') if expand else 'nil'}"
            )
            lines.append("                ),")
        lines.append("            ]")
        lines.append("        ),")
    lines.append("    ]")
    lines.append("}")
    lines.append("")
    return "\n".join(lines)


def main() -> int:
    catalog = json.loads(SRC.read_text())
    JAVA.parent.mkdir(parents=True, exist_ok=True)
    SWIFT.parent.mkdir(parents=True, exist_ok=True)
    JAVA.write_text(emit_java(catalog))
    SWIFT.write_text(emit_swift(catalog))
    print(f"wrote {JAVA.relative_to(ROOT)}")
    print(f"wrote {SWIFT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
