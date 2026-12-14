#!/usr/bin/env python3
"""Check actual decoded release manifest against the M2 security policy."""
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
APP = "com.sl.uptivue"
SIGNATURE_PERMISSION = APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
NETWORK_PERMISSIONS = {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}
PROFILE_RECEIVER = "androidx.profileinstaller.ProfileInstallReceiver"
NOTIFICATION_SERVICE = APP + ".data.notification.NotificationObservationService"
SCHEDULE_SERVICE = APP + ".data.system.ScheduleProbeService"
PROFILE_ACTIONS = {
    "androidx.profileinstaller.action.INSTALL_PROFILE",
    "androidx.profileinstaller.action.SKIP_FILE",
    "androidx.profileinstaller.action.SAVE_PROFILE",
    "androidx.profileinstaller.action.BENCHMARK_OPERATION",
}
COMPONENTS = {"activity", "activity-alias", "receiver", "provider", "service"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def name(node):
    value = node.get(A + "name", "")
    if value.startswith("."):
        return APP + value
    return APP + "." + value if value and "." not in value else value


def verify_manifest(xml):
    root = ET.fromstring(xml)
    require(root.tag == "manifest" and root.get("package") == APP, "Unexpected package")
    apps = root.findall("application")
    require(len(apps) == 1, "Expected exactly one application")
    app = apps[0]
    for key in ("allowBackup", "fullBackupContent", "usesCleartextTraffic"):
        require(app.get(A + key) == "false", f"Unexpected {key}")
    require(app.get(A + "debuggable", "false") == "false", "Debuggable release refused")
    require(app.get(A + "testOnly", "false") == "false", "Test-only release refused")
    extraction = app.get(A + "dataExtractionRules", "")
    require(extraction.startswith("@") and extraction not in ("@null", "@0x00000000"), "Missing backup rules")
    require(app.get(A + "sharedUserId") is None and root.get(A + "sharedUserId") is None, "Shared UID refused")
    require(app.get(A + "backupAgent") is None, "Backup agent refused")
    require(app.get(A + "networkSecurityConfig") is None, "Unexpected network security configuration")
    require(not root.findall("instrumentation"), "Production instrumentation refused")
    permissions = []
    for node in root:
        if node.tag.startswith("uses-permission"):
            permission = node.get(A + "name")
            if permission in NETWORK_PERMISSIONS:
                require(node.tag == "uses-permission" and node.get(A + "maxSdkVersion") is None,
                        "Network permission must be unrestricted by SDK version")
            permissions.append(permission)
    require(len(permissions) == len(set(permissions)), "Duplicate requested permission")
    require(NETWORK_PERMISSIONS <= set(permissions) <= NETWORK_PERMISSIONS | {SIGNATURE_PERMISSION},
            "Missing required network permission or unexpected requested permission")
    definitions = root.findall("permission")
    require(all(node.get(A + "name") == SIGNATURE_PERMISSION and
                node.get(A + "protectionLevel") in ("signature", "0x00000002", "0x2", "2")
                for node in definitions), "Unexpected permission definition")
    require(len(definitions) == int(SIGNATURE_PERMISSION in permissions), "Signature permission definition mismatch")
    require(not root.findall("permission-tree") and not root.findall("permission-group"), "Unexpected permission declaration")
    components = []
    launcher = 0
    profile = 0
    notification_service = 0
    schedule_service = 0
    for node in app:
        if node.tag not in COMPONENTS:
            continue
        component = name(node)
        exported = node.get(A + "exported")
        require(bool(component), "Unnamed component")
        require(exported in ("true", "false") or
                (exported is None and node.tag != "provider" and not node.findall("intent-filter")),
                f"Ambiguous export policy: {component}")
        if component == NOTIFICATION_SERVICE:
            require(node.tag == "service" and exported == "false" and
                    node.get(A + "permission") == "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
                    "Notification listener must be private and system-bound")
            filters = node.findall("intent-filter")
            require(len(filters) == 1 and len(list(filters[0])) == 1 and
                    filters[0].find("action") is not None and filters[0].find("action").get(A + "name") ==
                    "android.service.notification.NotificationListenerService", "Unexpected listener intent filter")
            require(node.get(A + "process") is None and node.get(A + "isolatedProcess", "false") == "false" and
                    node.get(A + "directBootAware", "false") == "false", "Unexpected listener process policy")
            notification_service += 1
        if component == SCHEDULE_SERVICE:
            require(node.tag == "service" and exported == "false" and
                    node.get(A + "permission") == "android.permission.BIND_JOB_SERVICE",
                    "Schedule probe service must be private and system-bound")
            require(not node.findall("intent-filter") and node.get(A + "process") is None and
                    node.get(A + "isolatedProcess", "false") == "false" and
                    node.get(A + "directBootAware", "false") == "false",
                    "Unexpected schedule probe service configuration")
            schedule_service += 1
        if exported == "true":
            if node.tag == "activity" and component == APP + ".MainActivity":
                filters = node.findall("intent-filter")
                require(len(filters) == 1, "Unexpected launcher filters")
                require({x.get(A + "name") for x in filters[0].findall("action")} ==
                        {"android.intent.action.MAIN"}, "Unexpected launcher action")
                require({x.get(A + "name") for x in filters[0].findall("category")} ==
                        {"android.intent.category.LAUNCHER"}, "Unexpected launcher category")
                require(not filters[0].findall("data"), "Unexpected launcher deep link")
                launcher += 1
            elif node.tag == "receiver" and component == PROFILE_RECEIVER:
                require(node.get(A + "permission") == "android.permission.DUMP", "Profile receiver must require DUMP")
                actions = {x.get(A + "name") for f in node.findall("intent-filter") for x in f.findall("action")}
                require(bool(actions) and actions <= PROFILE_ACTIONS, "Unexpected profile receiver action")
                require(all(not f.findall("data") for f in node.findall("intent-filter")), "Unexpected profile receiver data")
                profile += 1
            else:
                raise ValueError(f"Unexpected exported component: {component}")
        require(not (node.tag == "provider" and (node.get(A + "grantUriPermissions", "false") != "false"
                                                 or node.findall("grant-uri-permission"))),
                "Unexpected URI grant capability")
        components.append({"kind": node.tag, "name": component, "exported": exported == "true",
                           "permission": node.get(A + "permission")})
    require(launcher == 1 and profile <= 1 and notification_service == 1 and schedule_service == 1,
            "Unexpected launcher/profile/listener/schedule component count")
    return {"package": APP, "permissions": permissions, "components": components,
            "allowBackup": False, "fullBackupContent": False, "usesCleartextTraffic": False,
            "debuggable": False, "dataExtractionRules": extraction}


def main():
    if len(sys.argv) != 3:
        raise SystemExit("Usage: verify_release_manifest.py <decoded-manifest.xml> <report.json>")
    result = verify_manifest(Path(sys.argv[1]).read_text(encoding="utf-8"))
    Path(sys.argv[2]).write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print("Release manifest security policy passed")


if __name__ == "__main__":
    main()
