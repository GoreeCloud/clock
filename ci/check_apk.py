#!/usr/bin/env python3
"""Checks the finished app file, not the source: what it may do on the phone and what other apps can reach.

Usage: check_apk.py AAPT2 APK
"""
# SPDX-License-Identifier: Apache-2.0
import re
import subprocess
import sys

PACKAGE = "com.goreecloud.clock"
P = "android.permission."
ALLOWED = {P + name for name in (
    "USE_EXACT_ALARM", "SCHEDULE_EXACT_ALARM", "RECEIVE_BOOT_COMPLETED", "WAKE_LOCK", "VIBRATE", "POST_NOTIFICATIONS",
    "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SYSTEM_EXEMPTED",
)}
NEEDED = {P + "USE_EXACT_ALARM", P + "RECEIVE_BOOT_COMPLETED"}
OPEN_TO_OTHERS: set[str] = set()


def problems(tree: str) -> list[str]:
    """Reads the text form of a manifest and lists everything that breaks a rule."""
    found, parts = [], []
    for line in tree.splitlines():
        element = re.match(r"\s*E: ([\w-]+)", line)
        if element:
            parts.append((element[1], {}))
            continue
        value = re.match(r'\s*A: (?:http://schemas\.android\.com/apk/res/android:)?([\w.]+)(?:\(0x[0-9a-f]+\))?=(?:"([^"]*)"|(\S+))', line)
        if value and parts:
            parts[-1][1][value[1]] = value[2] if value[2] is not None else value[3]
    if not parts or parts[0][1].get("package") != PACKAGE:
        found.append("This is not Clock")
    asked = {a.get("name", "") for kind, a in parts if kind.startswith("uses-permission")}
    found += [f"Permission that Clock must not have: {name}" for name in sorted(asked - ALLOWED)]
    found += [f"Permission that is missing: {name}" for name in sorted(NEEDED - asked)]
    for kind, a in parts:
        name = a.get("name", "")
        if kind in ("activity", "activity-alias", "service", "receiver", "provider"):
            if a.get("exported") == "true" and name not in OPEN_TO_OTHERS:
                found.append(f"Other apps can reach {name}")
            # On the application alone it counts for nothing. Android looks at each part.
            if name.startswith(PACKAGE + ".") and a.get("directBootAware") != "true":
                found.append(f"Would not run before the first unlock: {name}")
        if kind == "application":
            if a.get("usesCleartextTraffic") != "false":
                found.append("Plain web traffic is not switched off")
    return found


def main() -> int:
    aapt2, apk = sys.argv[1:3]
    tree = subprocess.run([aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk], check=True, capture_output=True, text=True).stdout
    found = problems(tree)
    print("\n".join(found) if found else "The app file keeps its promises: no internet permission, other apps can reach nothing, and all of it runs before the first unlock.")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
