import contextlib
import io
import os
import sys
import traceback
import importlib.metadata


def run_code(source, working_directory):
    """Execute Python source in a persistent interpreter namespace."""
    os.chdir(working_directory)
    namespace = globals().setdefault("_terminal_namespace", {
        "__name__": "__main__",
        "__builtins__": __builtins__,
    })
    namespace["__file__"] = "<terminal>"
    output = io.StringIO()
    try:
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(output):
            exec(compile(source, namespace.get("__file__", "<terminal>"), "exec"), namespace)
    except SystemExit as exc:
        if exc.code not in (None, 0):
            print("SystemExit:", exc.code, file=output)
    except BaseException:
        traceback.print_exc(file=output)
    return output.getvalue()


def version():
    return sys.version


def package_list():
    rows = []
    for dist in sorted(importlib.metadata.distributions(), key=lambda d: (d.metadata.get("Name") or "").lower()):
        name = dist.metadata.get("Name") or "unknown"
        rows.append(f"{name}=={dist.version}")
    return "\n".join(rows) if rows else "No bundled third-party packages found."


def package_info(name):
    try:
        dist = importlib.metadata.distribution(name)
        return f"{dist.metadata.get('Name')}=={dist.version}\n{dist.metadata.get('Summary', '')}"
    except importlib.metadata.PackageNotFoundError:
        return f"Package not found: {name}"
