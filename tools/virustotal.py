"""Has VirusTotal check the files of a release, and prints lines with the links for the release notes.

    python tools/virustotal.py <key file> <file>...

The key file holds the API key from https://www.virustotal.com/gui/my-apikey and nothing else. Keep it outside the repository.
VirusTotal shares uploaded files with antivirus companies, so give it only files that are published anyway.
"""
import hashlib
import json
import os
import pathlib
import sys
import time
import urllib.error
import urllib.request
import uuid

API = os.environ.get("VIRUSTOTAL_API", "https://www.virustotal.com/api/v3")
PAUSE = float(os.environ.get("VIRUSTOTAL_PAUSE", 20))  # A free key may ask four times a minute.


def request(url, key, body=None, content_type=None):
    headers = {"x-apikey": key, "accept": "application/json"}
    if content_type:
        headers["content-type"] = content_type
    with urllib.request.urlopen(urllib.request.Request(url, body, headers), timeout=600) as answer:
        return json.load(answer)["data"]


def upload(path, key):
    # The plain address takes up to 32 MB. This one takes 650.
    url = request(API + "/files/upload_url", key)
    boundary = uuid.uuid4().hex
    head = f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{path.name}"\r\n\r\n'
    body = head.encode() + path.read_bytes() + f"\r\n--{boundary}--\r\n".encode()
    return request(url, key, body, f"multipart/form-data; boundary={boundary}")["id"]


def check(path, key):
    """Returns how many of how many scanners call the file harmful, and its SHA-256."""
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    try:
        counts = request(f"{API}/files/{digest}", key)["attributes"].get("last_analysis_stats")
    except urllib.error.HTTPError as error:
        if error.code != 404:
            raise
        counts = None
    if not counts or not any(counts.values()):
        analysis = upload(path, key)
        for _ in range(60):
            time.sleep(PAUSE)
            attributes = request(f"{API}/analyses/{analysis}", key)["attributes"]
            if attributes["status"] == "completed":
                counts = attributes["stats"]
                break
        else:
            raise SystemExit(f"{path.name}: no result yet, run this again later")
    harmful = counts["malicious"] + counts["suspicious"]
    return harmful, harmful + counts["undetected"] + counts["harmless"], digest


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    key = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8-sig").strip()
    found = False
    for name in sys.argv[2:]:
        path = pathlib.Path(name)
        try:
            harmful, scanners, digest = check(path, key)
        except urllib.error.HTTPError as error:
            raise SystemExit(f"{path.name}: VirusTotal answered {error.code} {error.reason}") from None
        found |= harmful > 0
        print(f"- `{path.name}`: {harmful} of {scanners} scanners, [VirusTotal](https://www.virustotal.com/gui/file/{digest})",
              flush=True)
    return found  # Exit code 1 when a scanner finds something.


if __name__ == "__main__":
    sys.exit(main())
