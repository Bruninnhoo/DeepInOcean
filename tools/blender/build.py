"""Cuts every creature anew and writes the .obj files the mod reads, and the .blend files to open by hand:

    blender -b --factory-startup --python tools/blender/build.py -- . [name ...]

With no name it does all of them. Needs nothing but Blender.
"""

import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
if HERE not in sys.path:
    sys.path.insert(0, HERE)

import importlib

from shapes import write

ALL = ["anchova", "olho", "pedra"]


def main():
    args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    folder = args[0] if args else "."
    names = args[1:] or ALL
    for name in names:
        module = importlib.import_module(name)
        # A file that holds several models of a kind, like the rocks, says so with KINDS
        if hasattr(module, "KINDS"):
            for sub in module.KINDS:
                write(sub, module.build(sub), folder)
        else:
            write(name, module.build(), folder)


main()
