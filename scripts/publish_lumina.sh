#!/usr/bin/env bash
set -euo pipefail
APK="${1:?Usage: publish_lumina.sh <apk_path> <version_code> <version_name>}"
VC="${2:?version_code required}"
VN="${3:?version_name required}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REL_DIR="$ROOT/releases/lumina-studio"
MANIFEST="$REL_DIR/manifest.json"
DEST="$REL_DIR/lumina-studio-v${VN}-b${VC}.apk"
SHA=$(shasum -a 256 "$APK" | awk '{print $1}')
SIZE=$(stat -f%z "$APK")

python3 - "$MANIFEST" "$VC" "$VN" "$SHA" "$SIZE" "$DEST" <<'PY'
import json, os, sys
mpath, vc, vn, sha, size, dest = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4], int(sys.argv[5]), sys.argv[6]
data = json.load(open(mpath)) if os.path.exists(mpath) else {"package": "com.luminastudio.app", "releases": []}
for r in data["releases"]:
    if r["version_code"] == vc and r["sha256"] != sha:
        print(f"ERROR: versionCode {vc} already exists in manifest with different SHA-256 ({r['sha256']} != {sha})!", file=sys.stderr)
        sys.exit(1)
if os.path.exists(dest):
    print(f"ERROR: immutable archive {dest} already exists!", file=sys.stderr)
    sys.exit(1)
PY

cp "$APK" "$DEST"
echo "$SHA  $(basename "$DEST")" > "${DEST}.sha256"
python3 - "$MANIFEST" "$VC" "$VN" "$SHA" "$SIZE" "$(basename "$DEST")" <<'PY'
import json, sys
mpath, vc, vn, sha, size, fname = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4], int(sys.argv[5]), sys.argv[6]
data = json.load(open(mpath))
if not any(r["version_code"] == vc for r in data["releases"]):
    data["releases"].append({
        "version_code": vc, "version_name": vn, "file": fname,
        "size_bytes": size, "sha256": sha, "github_tag": f"lumina-studio-v{vn}"
    })
json.dump(data, open(mpath, "w"), indent=2)
PY
echo "Archived immutable $DEST (sha256=$SHA, size=$SIZE)"
