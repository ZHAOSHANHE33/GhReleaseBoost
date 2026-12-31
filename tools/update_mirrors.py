"""每日巡检 GitHub Release 加速镜像候选池，择优写入 mirrors.json。

用法：python tools/update_mirrors.py
环境变量：
  GITHUB_REPOSITORY  默认 ZHAOSHANHE33/GhReleaseBoost
  GH_TOKEN           可选，拿 GitHub API 额度 / 可能用于私有资产
逻辑：
  1. 取最新 Release 的一个 APK 资产作为真实测试文件（即我们 App 实际要下载的东西）。
  2. 并发请求每个候选前缀 + 测试 URL，Range 取前 64KB，要求 200/206 且 >=8KB，按吞吐排序。
  3. 取前 MAX_MIRRORS 个写入 mirrors.json，version 递增；无可用则保留旧文件退出 0。
"""
import concurrent.futures
import datetime
import json
import os
import sys
import time
import urllib.request
import urllib.error

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CANDIDATES_FILE = os.path.join(ROOT, "mirrors-candidates.txt")
OUTPUT_FILE = os.path.join(ROOT, "mirrors.json")
REPO = os.environ.get("GITHUB_REPOSITORY", "ZHAOSHANHE33/GhReleaseBoost").strip()
TOKEN = os.environ.get("GH_TOKEN", "").strip()

MAX_MIRRORS = 8
PROBE_BYTES = 64 * 1024
MIN_BYTES = 8 * 1024
TIMEOUT = 8
WORKERS = 12
LABEL_MAX = 32


def read_candidates(path):
    out = []
    seen = set()
    with open(path, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            if not line.startswith("http"):
                continue
            if line[-1] != "/":
                line += "/"
            if line not in seen:
                seen.add(line)
                out.append(line)
    return out


def api_json(url):
    headers = {"User-Agent": "GhReleaseBoost-mirror-check", "Accept": "application/vnd.github+json"}
    if TOKEN:
        headers["Authorization"] = f"Bearer {TOKEN}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=20) as r:
        return json.loads(r.read())


def pick_test_url():
    """优先用最新 Release 里的 APK 资产，这样测的是真实下载链路。"""
    try:
        rel = api_json(f"https://api.github.com/repos/{REPO}/releases/latest")
        assets = rel.get("assets", [])
        apks = [a for a in assets if a["name"].endswith(".apk")]
        target = (apks or assets or [None])[0]
        if target and target.get("browser_download_url"):
            return target["browser_download_url"], target["name"]
    except Exception as exc:
        print("latest release api failed:", exc, file=sys.stderr)
    # 兜底：用仓库内一个已有文件（仍走 GitHub 链路）
    return f"https://raw.githubusercontent.com/{REPO}/main/mirrors-candidates.txt", "mirrors-candidates.txt"


def probe(prefix, test_url):
    url = prefix + test_url
    started = time.time()
    try:
        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": "GhReleaseBoost",
                "Range": f"bytes=0-{PROBE_BYTES - 1}",
            },
        )
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            status = r.status
            if status not in (200, 206):
                return None
            got = 0
            first = None
            while got < PROBE_BYTES:
                chunk = r.read(8192)
                if not chunk:
                    break
                if first is None:
                    first = time.time() - started
                got += len(chunk)
            elapsed = max(time.time() - started, 0.001)
            if got < MIN_BYTES:
                return None
            # 总分：吞吐为主，首字节稍作惩罚，避免只靠连接快但下载慢的源排前面
            speed_bps = got / elapsed
            return {
                "prefix": prefix,
                "label": label_for(prefix),
                "speedKBps": round(speed_bps / 1024, 1),
                "firstByteMs": round((first or 0) * 1000),
                "score": speed_bps + (got / max((first or elapsed), 0.001)) * 0.25,
            }
    except Exception:
        return None


def label_for(prefix):
    host = prefix.split("://", 1)[-1].split("/", 1)[0]
    return host[:LABEL_MAX]


def main():
    candidates = read_candidates(CANDIDATES_FILE)
    if not candidates:
        print("no candidates", file=sys.stderr)
        return 0
    test_url, test_name = pick_test_url()
    print(f"candidates={len(candidates)} test={test_name}")

    results = []
    with concurrent.futures.ThreadPoolExecutor(WORKERS) as pool:
        for row in pool.map(lambda p: probe(p, test_url), candidates):
            if row:
                results.append(row)
    results.sort(key=lambda x: x["score"], reverse=True)
    top = results[:MAX_MIRRORS]
    print("alive:", len(results))
    for row in top:
        print(f"  {row['label']:<32} {row['speedKBps']:>7.1f} KB/s  first={row['firstByteMs']}ms")

    if len(top) < 2:
        print("not enough alive mirrors, keep existing mirrors.json", file=sys.stderr)
        return 0

    old_version = 0
    if os.path.exists(OUTPUT_FILE):
        try:
            with open(OUTPUT_FILE, "r", encoding="utf-8") as f:
                old_version = int(json.load(f).get("version", 0))
        except Exception:
            old_version = 0

    payload = {
        "version": old_version + 1,
        "updatedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "mirrors": [{"label": r["label"], "prefix": r["prefix"]} for r in top],
    }
    with open(OUTPUT_FILE, "w", encoding="utf-8", newline="\n") as f:
        json.dump(payload, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("wrote mirrors.json version", payload["version"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
