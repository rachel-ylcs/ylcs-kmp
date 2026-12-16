"""Upload a signed HarmonyOS .app package and submit it to Huawei AGC AppTest invitation testing."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

AGC_API_BASE = "https://connect-api.cloud.huawei.com"
POLL_INTERVAL_SECONDS = 10
POLL_MAX_ATTEMPTS = 60
MAX_TEST_DURATION_MS = (90 * 24 * 60 * 60 - 60) * 1000


def request_json(method: str, url: str, headers: dict[str, str], payload: dict | None = None) -> dict:
    body = json.dumps(payload, ensure_ascii=False).encode("utf-8") if payload is not None else None
    req_headers = dict(headers)
    if body is not None:
        req_headers["Content-Type"] = "application/json"
    req = Request(url, data=body, headers=req_headers, method=method)
    try:
        with urlopen(req, timeout=60) as resp:
            data = json.loads(resp.read().decode("utf-8"))
    except HTTPError as exc:
        detail = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"HTTP {exc.code} {method} {url}: {detail}") from exc
    ret = data.get("ret")
    if isinstance(ret, dict) and ret.get("code") != 0:
        raise RuntimeError(f"AGC API error on {method} {url}: {data}")
    return data


def get_access_token(client_id: str, client_secret: str) -> str:
    data = request_json(
        "POST",
        f"{AGC_API_BASE}/api/oauth2/v1/token",
        headers={},
        payload={
            "grant_type": "client_credentials",
            "client_id": client_id,
            "client_secret": client_secret,
        },
    )
    return data["access_token"]


def upload_to_obs(app_path: Path, app_id: str, file_name: str, auth_headers: dict[str, str]) -> str:
    raw = app_path.read_bytes()
    digest = hashlib.sha256(raw).hexdigest()
    query = urlencode({
        "appId": app_id,
        "fileName": file_name,
        "contentLength": len(raw),
        "sha256": digest,
        "releaseType": 6,
    })
    info = request_json("GET", f"{AGC_API_BASE}/api/publish/v2/upload-url/for-obs?{query}", auth_headers)
    url_info = info["urlInfo"]
    upload_headers = dict(url_info["headers"])
    upload_headers["Content-Type"] = "application/octet-stream"
    upload_headers["Content-Length"] = str(len(raw))
    req = Request(url_info["url"], data=raw, headers=upload_headers, method="PUT")
    try:
        with urlopen(req, timeout=600) as resp:
            resp.read()
    except HTTPError as exc:
        detail = exc.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"OBS upload failed HTTP {exc.code}: {detail}") from exc
    return info["objectId"]


def add_test_package(app_id: str, file_name: str, object_id: str, auth_headers: dict[str, str]) -> str:
    query = urlencode({"appId": app_id})
    data = request_json(
        "POST",
        f"{AGC_API_BASE}/api/publish/v2/test/version/pkg?{query}",
        auth_headers,
        payload={
            "distributeMode": 1,
            "file": {
                "fileName": file_name,
                "objectId": object_id,
            },
        },
    )
    return data["pkgVersion"][0]


def wait_package_ready(app_id: str, pkg_id: str, auth_headers: dict[str, str]) -> None:
    query = urlencode({"appId": app_id, "pkgIds": pkg_id})
    url = f"{AGC_API_BASE}/api/publish/v3/package/compile/status?{query}"
    for attempt in range(1, POLL_MAX_ATTEMPTS + 1):
        data = request_json("GET", url, auth_headers)
        state = data["pkgStateList"][0]
        status = state["successStatus"]
        if status == 0:
            return
        if status == 1:
            print(f"Package {pkg_id} compiling ({attempt}/{POLL_MAX_ATTEMPTS})...")
            time.sleep(POLL_INTERVAL_SECONDS)
            continue
        raise RuntimeError(f"Package {pkg_id} compilation failed: {state}")
    raise TimeoutError(f"Timed out waiting for package {pkg_id} compilation")


def create_test_version(app_id: str, version_name: str, auth_headers: dict[str, str]) -> str:
    query = urlencode({"appId": app_id})
    data = request_json(
        "POST",
        f"{AGC_API_BASE}/api/publish/v2/test/app/version?{query}",
        auth_headers,
        payload={
            "releaseType": 6,
            "testType": 3,
            "onshelfSelfDetect": 0,
            "testDesc": f"银临茶舍 {version_name} 邀请测试"[:50],
        },
    )
    return data["versionId"]


def update_test_version(
    app_id: str,
    version_id: str,
    pkg_id: str,
    group_ids: list[str],
    auth_headers: dict[str, str],
) -> None:
    start_ms = int(time.time() * 1000)
    end_ms = start_ms + MAX_TEST_DURATION_MS
    query = urlencode({"appId": app_id})
    request_json(
        "PUT",
        f"{AGC_API_BASE}/api/publish/v2/test/app/version?{query}",
        auth_headers,
        payload={
            "versionId": version_id,
            "pkgId": pkg_id,
            "openTestInfo": {
                "startTime": start_ms,
                "endTime": end_ms,
            },
            "testTaskInfo": {
                "groupInfos": [{"groupId": group_id} for group_id in group_ids],
                "displayArea": "1",
                "needNotify": 1,
            },
        },
    )


def submit_test_version(app_id: str, version_id: str, auth_headers: dict[str, str]) -> None:
    query = urlencode({"appId": app_id})
    request_json(
        "POST",
        f"{AGC_API_BASE}/api/publish/v2/test/app/version/submit?{query}",
        auth_headers,
        payload={"versionId": version_id},
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--app", type=Path, required=True)
    parser.add_argument("--app-json", type=Path, required=True)
    args = parser.parse_args()

    client_id = os.environ["AGC_CLIENT_ID"]
    client_secret = os.environ["AGC_CLIENT_SECRET"]
    app_id = os.environ["AGC_APP_ID"]
    group_ids = [item.strip() for item in os.environ["AGC_TEST_GROUP_IDS"].split(",") if item.strip()]

    version_name = json.loads(args.app_json.read_text(encoding="utf-8"))["app"]["versionName"]
    file_name = f"ylcs-{version_name}.app"

    token = get_access_token(client_id, client_secret)
    auth_headers = {
        "client_id": client_id,
        "Authorization": f"Bearer {token}",
    }

    object_id = upload_to_obs(args.app, app_id, file_name, auth_headers)
    print(f"Uploaded {file_name} to OBS: {object_id}")

    pkg_id = add_test_package(app_id, file_name, object_id, auth_headers)
    print(f"Registered test package: {pkg_id}")

    wait_package_ready(app_id, pkg_id, auth_headers)
    print(f"Package ready: {pkg_id}")

    version_id = create_test_version(app_id, version_name, auth_headers)
    print(f"Created invitation test version: {version_id}")

    update_test_version(app_id, version_id, pkg_id, group_ids, auth_headers)
    print(f"Bound package {pkg_id} and groups {group_ids} to version {version_id}")

    submit_test_version(app_id, version_id, auth_headers)
    print(f"Submitted Huawei AppTest invitation test version {version_name} (versionId={version_id}, pkgId={pkg_id})")


if __name__ == "__main__":
    main()
