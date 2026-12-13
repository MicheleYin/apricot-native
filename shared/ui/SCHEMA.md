# Shared UI kit

**Edit sources, then regenerate consumers:**

```bash
python3 tools/regen_ui_kit.py
python3 tools/regen_copy.py              # blurbs from frontend/src/copy.rs
python3 tools/regen_settings_catalog.py  # device Settings rows
```

| Layer | Source of truth | Android | Apple |
|-------|-----------------|---------|-------|
| Tokens, chrome labels, filters, areas, icon ids | `shared/ui/kit.json` | `UiKit.java` | `Generated/UiKit.swift` |
| Device Settings rows / choices | `shared/ui/settings.json` | `DeviceSettingsCatalog.java` ← `PageModels.deviceSettings` | `Generated/SettingsCatalogData.swift` + `SettingsCatalog.swift` |
| Setting/help blurbs | `frontend/src/copy.rs` | `Copy.java` | `Generated/CopyCatalog.swift` |
| Layout helpers (views) | platform-native | `PocketUi.java` | `ANComponents.swift` |

Do not hand-edit generated files. Platform widgets stay native; only the catalogs are shared.
