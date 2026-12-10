"""Compatibility entry point: export the authored model without overwriting it."""
from pathlib import Path
import runpy

if __name__ == "__main__":
    runpy.run_path(str(Path(__file__).with_name("import-terra-armor-model.py")), run_name="__main__")
