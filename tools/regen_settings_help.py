#!/usr/bin/env python3
"""Deprecated — use tools/regen_copy.py (app-wide UI copy catalog)."""
import runpy
import sys
from pathlib import Path

print("regen_settings_help.py is deprecated; running tools/regen_copy.py", file=sys.stderr)
runpy.run_path(str(Path(__file__).with_name("regen_copy.py")), run_name="__main__")
