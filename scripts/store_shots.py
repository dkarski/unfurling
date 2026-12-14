#!/usr/bin/env python3
"""Application adapter for Ink Tools."""
from pathlib import Path
import store_shots_config
from ink_tools.store_shots import main


def load_ui():
    import uitest
    return uitest


if __name__ == '__main__':
    main(Path(__file__).resolve().parents[1], store_shots_config, load_ui)
