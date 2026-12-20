#!/usr/bin/env python3
"""Read-only compatibility probe for an OpenCode server running on the same device.

This does not install or start a server, read sessions, or change app data.
The endpoints are restricted to loopback, and HTTP redirects are not followed.
"""
import argparse
import base64
import json
import os
import re
import sys
import urllib.error
import urllib.request

MAX_RESPONSE = 64 * 1024


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def read_info(port, path, password=None):
    """Return status and an object response; never include credentials or response bodies in errors."""
    headers = {"Accept": "application/json"}
    if password is not None:
        token = base64.b64encode(("opencode:" + password).encode()).decode("ascii")
        headers["Authorization"] = "Basic " + token
    request = urllib.request.Request(f"http://127.0.0.1:{port}{path}", headers=headers)
    try:
        with urllib.request.build_opener(NoRedirect).open(request, timeout=3) as response:
            data = response.read(MAX_RESPONSE + 1)
            if len(data) > MAX_RESPONSE:
                return response.status, None
            try:
                value = json.loads(data)
            except (ValueError, UnicodeDecodeError):
                return response.status, None
            return response.status, value if isinstance(value, dict) else None
    except urllib.error.HTTPError as exc:
        code = exc.code
        exc.close()
        return code, None
    except (urllib.error.URLError, TimeoutError, OSError):
        return None, None


def safe_version(value):
    # Treat server text as untrusted; avoid printing terminal control sequences.
    return isinstance(value, str) and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9.+_-]{0,79}", value) is not None


def identify(port, password=None):
    """Recognize server shapes, not full feature compatibility or actual ARM32 operation."""
    status, data = read_info(port, "/global/health", password)
    if status == 200 and data and data.get("healthy") is True and safe_version(data.get("version")):
        return "v1", data["version"]
    if status in (401, 403):
        return "auth", None
    status2, data2 = read_info(port, "/api/info", password)
    if status2 == 200 and data2 and safe_version(data2.get("version")) and isinstance(data2.get("urls"), list):
        return "v2", data2["version"]
    if status2 in (401, 403):
        return "auth", None
    if status is None and status2 is None:
        return "unreachable", None
    return "unknown", None


def main(argv=None):
    parser = argparse.ArgumentParser(description="Identify a local OpenCode server without modifying it.")
    parser.add_argument("--port", type=int, default=4096)
    args = parser.parse_args(argv)
    if not 1 <= args.port <= 65535:
        parser.error("port must be between 1 and 65535")
    kind, version = identify(args.port, os.environ.get("OPENCODE_SERVER_PASSWORD"))
    if kind == "v1":
        print(f"OpenCode 1.x-style health response: {version}. Other APIs and ARM32 support are not verified.")
        return 0
    if kind == "v2":
        print(f"OpenCode 2.x-style API: {version}. cl0udly currently expects 1.x; adaptation is required.")
    elif kind == "auth":
        print("Server requires authentication or refused access. Set OPENCODE_SERVER_PASSWORD locally if appropriate.")
    elif kind == "unreachable":
        print("No server responded on the local port. This probe does not start a server.")
    else:
        print("A server responded, but its identity is not recognized. No compatibility was assumed.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
