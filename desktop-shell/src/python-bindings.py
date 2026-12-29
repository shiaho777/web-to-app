import importlib.util
import json
import os
import sys
from pathlib import Path

paths = (os.environ["WTA_NATIVE_LIB"], os.environ["WTA_NATIVE_BIN"])
if hasattr(os, "add_dll_directory"):
    handles = [os.add_dll_directory(path) for path in paths if os.path.isdir(path)]
with Path(__file__).with_name("modules.json").open(encoding="utf-8") as stream:
    bindings = dict(json.load(stream))


class ProjectExtensionFinder:
    @staticmethod
    def find_spec(fullname, path=None, target=None):
        if fullname in bindings:
            return importlib.util.spec_from_file_location(fullname, bindings[fullname])
        return None


sys.meta_path.insert(0, ProjectExtensionFinder)
