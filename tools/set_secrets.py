"""把签名密钥以加密 Secret 的形式写入 GitHub 仓库，避免明文提交到公开仓库。

用法：
    GH_TOKEN=xxx KEYSTORE_PASSWORD=xxx ./set_secrets.py
不随仓库分发（已列入 .gitignore），避免把口令写进代码。
"""
import base64
import json
import os
import sys
import urllib.request
from pathlib import Path

from nacl import encoding, public

REPO = os.environ.get("GH_REPO", "ZHAOSHANHE33/GhReleaseBoost")
TOKEN = os.environ["GH_TOKEN"]
PASSWORD = os.environ["KEYSTORE_PASSWORD"]
ALIAS = os.environ.get("KEY_ALIAS", "ghreleaseboost")
APP = Path(__file__).resolve().parent.parent / "app"


def api(path, method="GET", body=None):
    req = urllib.request.Request(
        f"https://api.github.com{path}",
        method=method,
        data=json.dumps(body).encode() if body is not None else None,
        headers={
            "Authorization": f"token {TOKEN}",
            "Accept": "application/vnd.github+json",
            "Content-Type": "application/json",
        },
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        raw = resp.read()
        return json.loads(raw) if raw else {}


def main():
    info = api(f"/repos/{REPO}/actions/secrets/public-key")
    box = public.SealedBox(public.PublicKey(info["key"].encode(), encoding.Base64Encoder()))

    values = {
        "KEYSTORE_BASE64": base64.b64encode((APP / "release.jks").read_bytes()).decode(),
        "KEYSTORE_PASSWORD": PASSWORD,
        "KEY_ALIAS": ALIAS,
        "KEY_PASSWORD": PASSWORD,
    }
    for name, value in values.items():
        sealed = base64.b64encode(box.encrypt(value.encode())).decode()
        api(
            f"/repos/{REPO}/actions/secrets/{name}",
            method="PUT",
            body={"encrypted_value": sealed, "key_id": info["key_id"]},
        )
        print(f"secret set: {name}")


if __name__ == "__main__":
    try:
        main()
    except KeyError as e:
        print(f"缺少环境变量：{e}", file=sys.stderr)
        raise SystemExit(1)
