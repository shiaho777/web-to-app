# Python

Runs a Python project on an on-device Python server; the WebView points at the local port.

## Import a project and check dependencies

1. Enable [Advanced features](/guide/more-features/about), open **Create App → Python** and select the project directory. For FastAPI, `app = FastAPI()` in `main.py` corresponds to `main:app`.
2. Verify the detected framework and entry. List third-party packages in `requirements.txt` and stay online for the first dependency install.
3. Preview a defined route. If the root returns 404, check for a `/` handler. For import errors, check the module path and dependencies.

![Choose the Python project directory](../screenshots/python.jpg "mark:20,176,320,51")

## Verify the entry point

Import selects a server based on the detected framework. FastAPI uses Uvicorn and Django uses Gunicorn. For a regular script, check the entry file, such as `app.py`. For a module entry, check both the module path and the application object name.

## Resolve dependency errors

- Check Python in [Runtime Manager](../more-features/runtime-management), then check the dependency tools in [Local Build Environment](../more-features/linux-environment).
- Installation is skipped when `requirements.txt` is empty or contains only comments or pip options. For missing modules, check the requirements and the project's `.pypackages` directory.
- For native extensions, check the Python version, Android architecture, required `.so` files and load order. Binaries from a desktop virtual environment may fail on Android.
- For missing styles, check static directories and URL paths. For a refused connection, check the [listening port](../more-features/port-manager).
