#!/usr/bin/env python3

import json
import sys


EXPECTED_PROJECT_ID = "gen-lang-client-0163749146"
EXPECTED_PACKAGE_NAME = "com.aistudio.qrswift.kxvpqm"
LEGACY_PROJECT_ID = "project-63197da1"


def fail(message: str) -> None:
    print(f"ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


if len(sys.argv) != 2:
    fail("usage: validate_google_services_json.py <path>")

path = sys.argv[1]
try:
    with open(path, "r", encoding="utf-8") as config_file:
        raw = config_file.read()
        config = json.loads(raw)
except (OSError, json.JSONDecodeError) as error:
    fail(f"google-services.json is missing or invalid: {error}")

if "client_secret" in raw:
    fail("google-services.json must not contain client_secret")
if LEGACY_PROJECT_ID in raw:
    fail(f"google-services.json references legacy project {LEGACY_PROJECT_ID}")

project_id = config.get("project_info", {}).get("project_id")
if project_id != EXPECTED_PROJECT_ID:
    fail(
        f"google-services.json project_id must be {EXPECTED_PROJECT_ID}; "
        f"found {project_id or 'missing'}"
    )

clients = config.get("client", [])
if not clients:
    fail("google-services.json has no Android client")

primary_client = clients[0]
client_info = primary_client.get("client_info", {})
android_info = client_info.get("android_client_info", {})
package_name = android_info.get("package_name")
if package_name != EXPECTED_PACKAGE_NAME:
    fail(
        f"google-services.json package_name must be {EXPECTED_PACKAGE_NAME}; "
        f"found {package_name or 'missing'}"
    )

oauth_types = {
    oauth_client.get("client_type")
    for oauth_client in primary_client.get("oauth_client", [])
}
if not {1, 3}.issubset(oauth_types):
    fail("google-services.json must contain OAuth client types 1 and 3")
