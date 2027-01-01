#!/usr/bin/env python3
"""Automated music source & NewPipeExtractor updater for YTM Floss.

Uses only the Python 3 standard library.
- Refreshes healthy Piped, Invidious, and Audius endpoints in sources/sources.json
  and updates bundled fallback constants in MultiSourceResolver.kt.
- Checks TeamNewPipe/NewPipeExtractor latest release; optionally verifies with Gradle
  and automatically reverts if incompatible (e.g. newer Kotlin metadata required).
- Decides whether a new signed release is needed and, with --bump-release, bumps
  Android & Desktop patch versions and changelogs across all 7 versioned files.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parent.parent
SOURCES_JSON = ROOT / "sources" / "sources.json"
MULTI_SOURCE_KT = (
    ROOT / "app/src/main/java/io/github/reehalrohit/ytmfloss/data/MultiSourceResolver.kt"
)
APP_GRADLE = ROOT / "app/build.gradle.kts"
DESKTOP_GRADLE = ROOT / "desktop/build.gradle.kts"
DESKTOP_APP_KT = (
    ROOT / "desktop/src/main/kotlin/io/github/reehalrohit/ytmfloss/desktop/DesktopApp.kt"
)
INNERTUBE_KT = (
    ROOT / "app/src/main/java/io/github/reehalrohit/ytmfloss/data/InnerTubeStreamFallback.kt"
)
CHANGELOG_KT = (
    ROOT / "app/src/main/java/io/github/reehalrohit/ytmfloss/data/ChangelogStore.kt"
)
DESKTOP_DIALOGS_KT = (
    ROOT / "desktop/src/main/kotlin/io/github/reehalrohit/ytmfloss/desktop/DesktopDialogs.kt"
)
DESKTOP_UPDATES_KT = (
    ROOT / "desktop/src/main/kotlin/io/github/reehalrohit/ytmfloss/desktop/DesktopLinksAndUpdates.kt"
)
DESKTOP_LYRICS_KT = (
    ROOT / "desktop/src/main/kotlin/io/github/reehalrohit/ytmfloss/desktop/DesktopLyricsRepo.kt"
)
DESKTOP_SPONSOR_KT = (
    ROOT / "desktop/src/main/kotlin/io/github/reehalrohit/ytmfloss/desktop/DesktopSponsorBlock.kt"
)

PROBE_VIDEO_ID = "dQw4w9WgXcQ"
USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

PIPED_SEED_CANDIDATES = [
    "https://api.piped.private.coffee",
    "https://pipedapi.kavin.rocks",
    "https://pipedapi.adminforge.de",
    "https://pipedapi.drgns.space",
    "https://pipedapi.reallyaweso.me",
    "https://pipedapi.ducks.party",
    "https://pipedapi.moomoo.me",
    "https://pipedapi.leptons.xyz",
    "https://pipedapi.wireway.ch",
]

MAX_INSTANCES = 5


def fetch_text(url: str, timeout: float = 8.0, headers: dict[str, str] | None = None) -> str | None:
    hdrs = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    req = urllib.request.Request(url, headers=hdrs)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            if resp.status != 200:
                return None
            return resp.read().decode("utf-8", errors="ignore")
    except Exception:
        return None


def parse_semver(tag: str) -> tuple[int, ...]:
    clean = tag.strip().lstrip("vV").split("-")[0]
    parts: list[int] = []
    for p in clean.split("."):
        digits = "".join(ch for ch in p if ch.isdigit())
        parts.append(int(digits) if digits else 0)
    return tuple(parts)


def is_newer_version(remote: str, current: str) -> bool:
    r = parse_semver(remote)
    c = parse_semver(current)
    max_len = max(len(r), len(c))
    return r + (0,) * (max_len - len(r)) > c + (0,) * (max_len - len(c))


def dedupe_https(urls: list[str]) -> list[str]:
    out: list[str] = []
    for raw in urls:
        u = raw.strip().rstrip("/")
        if not u.startswith("https://"):
            continue
        if any(bad in u for bad in (".onion", ".i2p", ".ygg", "-ygg.")):
            continue
        if u not in out:
            out.append(u)
    return out


def probe_audius(current_base: str) -> tuple[str, bool]:
    """Returns (best_base_url, changed_due_to_outage)."""
    def is_healthy(base: str) -> bool:
        body = fetch_text(f"{base.rstrip('/')}/tracks/trending?app_name=YTMFloss&time=week", timeout=8.0)
        if not body:
            return False
        try:
            data = json.loads(body).get("data")
            return isinstance(data, list) and len(data) > 0
        except Exception:
            return False

    if is_healthy(current_base):
        return current_base.rstrip("/"), False

    selector = fetch_text("https://api.audius.co", timeout=8.0)
    if selector:
        try:
            nodes = json.loads(selector).get("data", [])
            for node in nodes[:8]:
                if not isinstance(node, str) or not node.startswith("https://"):
                    continue
                candidate = f"{node.rstrip('/')}/v1"
                if is_healthy(candidate):
                    return candidate, True
        except Exception:
            pass
    return current_base.rstrip("/"), False


def probe_piped(current: list[str]) -> tuple[list[str], bool]:
    """Returns (ordered_instances, live_verified)."""
    candidates: list[str] = list(current) + list(PIPED_SEED_CANDIDATES)

    # Secondary directory API (when reachable)
    dir_body = fetch_text("https://piped-instances.kavin.rocks/", timeout=6.0)
    if dir_body:
        try:
            for item in json.loads(dir_body):
                api_url = str(item.get("api_url", "")).strip()
                if api_url.startswith("https://"):
                    candidates.append(api_url)
        except Exception:
            pass

    # Official TeamPiped markdown list
    md_body = fetch_text(
        "https://raw.githubusercontent.com/TeamPiped/documentation/main/content/docs/public-instances/index.md",
        timeout=8.0,
        headers={"Accept": "text/plain"},
    )
    if md_body:
        for found in re.findall(r"https://[a-zA-Z0-9._-]+", md_body):
            if "api" in found.lower():
                candidates.append(found)

    candidates = dedupe_https(candidates)[:30]
    healthy: list[tuple[float, str]] = []

    for base in candidates:
        t0 = time.monotonic()
        body = fetch_text(f"{base}/streams/{PROBE_VIDEO_ID}", timeout=6.0)
        if not body:
            continue
        try:
            streams = json.loads(body).get("audioStreams")
            if isinstance(streams, list) and any(s.get("url") for s in streams if isinstance(s, dict)):
                healthy.append((time.monotonic() - t0, base))
        except Exception:
            continue

    if healthy:
        healthy.sort(key=lambda pair: pair[0])
        return [u for _, u in healthy[:MAX_INSTANCES]], True

    # Preserve existing list if runner IP is blocked from public Piped probes
    return dedupe_https(current)[:MAX_INSTANCES], False


def probe_invidious(current: list[str]) -> tuple[list[str], bool]:
    """Returns (ordered_instances, live_verified)."""
    dir_urls_all: list[str] = []
    dir_urls_api: list[str] = []

    dir_body = fetch_text("https://api.invidious.io/instances.json?sort_by=health", timeout=8.0)
    if dir_body:
        try:
            items = json.loads(dir_body)
            for _name, info in items:
                if not isinstance(info, dict) or info.get("type") != "https":
                    continue
                uri = str(info.get("uri", "")).strip().rstrip("/")
                if not uri.startswith("https://") or any(x in uri for x in (".onion", ".i2p", ".ygg", "-ygg.")):
                    continue
                uptime = (info.get("monitor") or {}).get("uptime")
                if info.get("api") is True:
                    dir_urls_api.append(uri)
                if uptime is not None and float(uptime) >= 95.0:
                    dir_urls_all.append(uri)
        except Exception:
            pass

    candidates = dedupe_https(dir_urls_api + dir_urls_all + current)
    healthy: list[tuple[float, str]] = []

    for base in candidates[:20]:
        t0 = time.monotonic()
        body = fetch_text(f"{base}/api/v1/videos/{PROBE_VIDEO_ID}?fields=adaptiveFormats", timeout=6.0)
        if not body:
            continue
        try:
            formats = json.loads(body).get("adaptiveFormats")
            if isinstance(formats, list) and any(
                isinstance(f, dict) and str(f.get("type", "")).startswith("audio/") and f.get("url")
                for f in formats
            ):
                healthy.append((time.monotonic() - t0, base))
        except Exception:
            continue

    if healthy:
        healthy.sort(key=lambda pair: pair[0])
        return [u for _, u in healthy[:MAX_INSTANCES]], True

    # Fallback: use official api.invidious.io healthy HTTPS list (API-enabled first)
    if dir_urls_api or dir_urls_all:
        fallback = dedupe_https(dir_urls_api + dir_urls_all)[:MAX_INSTANCES]
        return fallback, False

    return dedupe_https(current)[:MAX_INSTANCES], False


def fetch_latest_newpipe_tag() -> str | None:
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "YTM-Floss-AutoUpdater/1.0"}
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    body = fetch_text(
        "https://api.github.com/repos/TeamNewPipe/NewPipeExtractor/releases/latest",
        timeout=10.0,
        headers=headers,
    )
    if not body:
        return None
    try:
        tag = str(json.loads(body).get("tag_name", "")).strip()
        return tag or None
    except Exception:
        return None


def read_current_newpipe_version() -> str:
    txt = APP_GRADLE.read_text(encoding="utf-8")
    m = re.search(r'com\.github\.teamnewpipe:NewPipeExtractor:([^"\']+)', txt)
    if not m:
        raise RuntimeError("Could not find NewPipeExtractor version in app/build.gradle.kts")
    return m.group(1)


def replace_newpipe_version(old_ver: str, new_ver: str) -> None:
    for path, old_pat, new_pat in [
        (
            APP_GRADLE,
            f'com.github.teamnewpipe:NewPipeExtractor:{old_ver}',
            f'com.github.teamnewpipe:NewPipeExtractor:{new_ver}',
        ),
        (
            DESKTOP_GRADLE,
            f'com.github.teamnewpipe:NewPipeExtractor:{old_ver}',
            f'com.github.teamnewpipe:NewPipeExtractor:{new_ver}',
        ),
        (
            DESKTOP_APP_KT,
            f'NewPipeExtractor ({old_ver})',
            f'NewPipeExtractor ({new_ver})',
        ),
        (
            INNERTUBE_KT,
            f'NewPipeExtractor {old_ver}',
            f'NewPipeExtractor {new_ver}',
        ),
    ]:
        txt = path.read_text(encoding="utf-8")
        if old_pat in txt:
            path.write_text(txt.replace(old_pat, new_pat), encoding="utf-8")


def verify_gradle_build() -> tuple[bool, str]:
    proc = subprocess.run(
        ["./gradlew", ":app:testDebugUnitTest", ":desktop:test", "--no-daemon", "--console=plain"],
        cwd=ROOT,
        capture_output=True,
        text=True,
    )
    if proc.returncode == 0:
        return True, "Gradle unit tests passed"
    tail = "\n".join((proc.stdout + "\n" + proc.stderr).splitlines()[-20:])
    return False, tail


def update_kotlin_instance_lists(
    piped: list[str],
    invidious: list[str],
    audius_base: str,
) -> None:
    txt = MULTI_SOURCE_KT.read_text(encoding="utf-8")

    def format_list(name: str, items: list[str]) -> str:
        lines = ",\n".join(f'        "{u}"' for u in items)
        return f"    val {name} = listOf(\n{lines}\n    )"

    txt = re.sub(
        r"    val PIPED_INSTANCES = listOf\(\n.*?\n    \)",
        format_list("PIPED_INSTANCES", piped),
        txt,
        count=1,
        flags=re.DOTALL,
    )
    txt = re.sub(
        r"    val INVIDIOUS_INSTANCES = listOf\(\n.*?\n    \)",
        format_list("INVIDIOUS_INSTANCES", invidious),
        txt,
        count=1,
        flags=re.DOTALL,
    )
    txt = re.sub(
        r'    const val AUDIUS_API_BASE = "[^"]+"',
        f'    const val AUDIUS_API_BASE = "{audius_base}"',
        txt,
        count=1,
    )
    MULTI_SOURCE_KT.write_text(txt, encoding="utf-8")


def read_current_app_version() -> tuple[int, str]:
    txt = APP_GRADLE.read_text(encoding="utf-8")
    vc = re.search(r"versionCode\s*=\s*(\d+)", txt)
    vn = re.search(r'versionName\s*=\s*"([^"]+)"', txt)
    if not vc or not vn:
        raise RuntimeError("Could not parse versionCode / versionName in app/build.gradle.kts")
    return int(vc.group(1)), vn.group(1)


def bump_patch_version(version: str) -> str:
    parts = [int(p) for p in version.split(".")]
    while len(parts) < 3:
        parts.append(0)
    parts[-1] += 1
    return ".".join(str(p) for p in parts[:3])


def apply_version_bump(old_vc: int, old_ver: str, new_vc: int, new_ver: str, bullets: list[str]) -> None:
    # 1. app/build.gradle.kts
    txt = APP_GRADLE.read_text(encoding="utf-8")
    txt = re.sub(rf"versionCode\s*=\s*{old_vc}\b", f"versionCode = {new_vc}", txt, count=1)
    txt = re.sub(rf'versionName\s*=\s*"{re.escape(old_ver)}"', f'versionName = "{new_ver}"', txt, count=1)
    APP_GRADLE.write_text(txt, encoding="utf-8")

    # 2. ChangelogStore.kt
    cl_txt = CHANGELOG_KT.read_text(encoding="utf-8")
    bullet_lines = ",\n".join(f'                "{b.replace(chr(34), chr(39))}"' for b in bullets)
    new_entry = (
        "        ChangelogRelease(\n"
        f'            versionLabel = "v{new_ver}",\n'
        '            tagLabel = "Latest",\n'
        "            changes = listOf(\n"
        f"{bullet_lines}\n"
        "            )\n"
        "        ),\n"
    )
    old_latest_header = (
        "        ChangelogRelease(\n"
        f'            versionLabel = "v{old_ver}",\n'
        '            tagLabel = "Latest",\n'
    )
    if old_latest_header in cl_txt:
        cl_txt = cl_txt.replace(
            old_latest_header,
            new_entry + f"        ChangelogRelease(\n            versionLabel = \"v{old_ver}\",\n",
            1,
        )
    else:
        cl_txt = cl_txt.replace('tagLabel = "Latest",\n', "", 1)
        cl_txt = cl_txt.replace(
            "val releases: List<ChangelogRelease> = listOf(\n",
            "val releases: List<ChangelogRelease> = listOf(\n" + new_entry,
            1,
        )
    CHANGELOG_KT.write_text(cl_txt, encoding="utf-8")

    # 3. desktop/build.gradle.kts (use regex so Desktop re-aligns even if Android bumped alone)
    dg_txt = DESKTOP_GRADLE.read_text(encoding="utf-8")
    dg_txt = re.sub(
        r'val desktopVersion = "[^"]+"',
        f'val desktopVersion = "{new_ver}"',
        dg_txt,
        count=1,
    )
    DESKTOP_GRADLE.write_text(dg_txt, encoding="utf-8")

    # 4. DesktopDialogs.kt
    dd_txt = DESKTOP_DIALOGS_KT.read_text(encoding="utf-8")
    anchor = "    val notes = listOf(\n"
    desktop_note = (
        f'        "Desktop v{new_ver}" to listOf(\n'
        f'            "Automated source update aligned with YTM Floss v{new_ver}."\n'
        "        ),\n"
    )
    if anchor in dd_txt:
        dd_txt = dd_txt.replace(anchor, anchor + desktop_note, 1)
        DESKTOP_DIALOGS_KT.write_text(dd_txt, encoding="utf-8")

    # 5. DesktopLinksAndUpdates.kt
    du_txt = DESKTOP_UPDATES_KT.read_text(encoding="utf-8")
    du_txt = re.sub(
        r'const val CURRENT_VERSION = "[^"]+"',
        f'const val CURRENT_VERSION = "{new_ver}"',
        du_txt,
        count=1,
    )
    DESKTOP_UPDATES_KT.write_text(du_txt, encoding="utf-8")

    # 6. DesktopLyricsRepo.kt
    dl_txt = DESKTOP_LYRICS_KT.read_text(encoding="utf-8")
    DESKTOP_LYRICS_KT.write_text(
        re.sub(r"YTM-Floss-Desktop/\d+\.\d+\.\d+", f"YTM-Floss-Desktop/{new_ver}", dl_txt),
        encoding="utf-8",
    )

    # 7. DesktopSponsorBlock.kt
    ds_txt = DESKTOP_SPONSOR_KT.read_text(encoding="utf-8")
    DESKTOP_SPONSOR_KT.write_text(
        re.sub(r"YTM-Floss-Desktop/\d+\.\d+\.\d+", f"YTM-Floss-Desktop/{new_ver}", ds_txt),
        encoding="utf-8",
    )


def write_github_outputs(values: dict[str, str]) -> None:
    out_path = os.environ.get("GITHUB_OUTPUT")
    if not out_path:
        return
    with open(out_path, "a", encoding="utf-8") as fh:
        for k, v in values.items():
            clean = v.replace("\n", " ").strip()
            fh.write(f"{k}={clean}\n")


def main() -> int:
    parser = argparse.ArgumentParser(description="Update YTM Floss music sources and NewPipeExtractor")
    parser.add_argument("--dry-run", action="store_true", help="Report changes without modifying files")
    parser.add_argument("--verify-gradle", action="store_true", help="Run Gradle unit tests after NewPipeExtractor bump")
    parser.add_argument("--bump-release", action="store_true", help="Bump Android/Desktop patch version when release is needed")
    parser.add_argument("--force-release", action="store_true", help="Trigger version bump/release even if no sources changed")
    parser.add_argument(
        "--sync-and-release",
        action="store_true",
        help="Sync MultiSourceResolver.kt from current sources/sources.json (without overwriting it) and bump a patch release",
    )
    args = parser.parse_args()

    current = json.loads(SOURCES_JSON.read_text(encoding="utf-8"))
    old_piped: list[str] = list(current.get("pipedInstances", []))
    old_inv: list[str] = list(current.get("invidiousInstances", []))
    old_audius: str = str(current.get("audiusApiBase", "https://api.audius.co/v1")).rstrip("/")
    old_np: str = read_current_newpipe_version()

    if args.sync_and_release:
        clean_piped = dedupe_https(old_piped)
        clean_inv = dedupe_https(old_inv)
        clean_audius = old_audius if old_audius.startswith("https://") else "https://api.audius.co/v1"
        bullets = [
            f"Synced updated music sources ({len(clean_piped)} Piped, {len(clean_inv)} Invidious, Audius Open) and released for all platforms."
        ]
        new_version = ""
        if not args.dry_run:
            update_kotlin_instance_lists(clean_piped, clean_inv, clean_audius)
            if args.bump_release:
                old_vc, old_ver = read_current_app_version()
                new_vc = old_vc + 1
                new_ver = bump_patch_version(old_ver)
                apply_version_bump(old_vc, old_ver, new_vc, new_ver, bullets)
                new_version = new_ver
        summary = "; ".join(bullets)
        print("mode=sync-and-release")
        print(f"piped={clean_piped}")
        print(f"invidious={clean_inv}")
        print(f"audius={clean_audius}")
        print("should_release=true")
        if new_version:
            print(f"new_version={new_version}")
        print(f"summary={summary}")
        write_github_outputs(
            {
                "changed": "true",
                "should_release": "true",
                "new_version": new_version,
                "summary": summary,
                "extractor_note": f"Manual source sync (NewPipeExtractor {old_np})",
            }
        )
        return 0

    new_audius, audius_outage_switch = probe_audius(old_audius)
    new_piped, piped_live = probe_piped(old_piped)
    new_inv, inv_live = probe_invidious(old_inv)

    latest_np = fetch_latest_newpipe_tag()
    np_updated = False
    np_note = f"NewPipeExtractor up to date ({old_np})"

    if latest_np and is_newer_version(latest_np, old_np):
        if args.dry_run:
            np_note = f"NewPipeExtractor update available: {old_np} -> {latest_np} (dry-run, not tested)"
        else:
            replace_newpipe_version(old_np, latest_np)
            if args.verify_gradle:
                ok, detail = verify_gradle_build()
                if ok:
                    np_updated = True
                    np_note = f"Upgraded NewPipeExtractor {old_np} -> {latest_np} (tests passed)"
                else:
                    replace_newpipe_version(latest_np, old_np)
                    np_note = f"Skipped NewPipeExtractor {old_np} -> {latest_np}: Gradle build/tests failed"
                    print(f"::warning::{np_note}\n{detail}", file=sys.stderr)
            else:
                np_updated = True
                np_note = f"Upgraded NewPipeExtractor {old_np} -> {latest_np}"

    final_np = latest_np if np_updated and latest_np else old_np

    piped_changed = new_piped != old_piped
    inv_changed = new_inv != old_inv
    audius_changed = new_audius != old_audius
    sources_changed = piped_changed or inv_changed or audius_changed
    any_changed = sources_changed or np_updated

    # Always build and release a new version across all platforms whenever any source changes
    # (or when force_release is explicitly requested).
    should_release = any_changed or args.force_release

    bullets: list[str] = []
    if np_updated:
        bullets.append(f"Updated NewPipeExtractor to {final_np} for improved YouTube Music playback reliability.")
    if piped_changed:
        bullets.append(f"Refreshed Piped fallback instances ({len(new_piped)} configured).")
    if inv_changed:
        bullets.append(f"Refreshed Invidious fallback instances ({len(new_inv)} configured).")
    if audius_changed:
        bullets.append(f"Updated Audius Open API endpoint to {new_audius}.")
    if not bullets and args.force_release:
        bullets.append("Scheduled source verification and maintenance release.")

    new_version = ""
    if not args.dry_run and any_changed:
        updated_payload: dict[str, Any] = {
            "schemaVersion": 1,
            "updatedAt": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "newPipeExtractorVersion": final_np,
            "pipedInstances": new_piped,
            "invidiousInstances": new_inv,
            "audiusApiBase": new_audius,
        }
        SOURCES_JSON.write_text(json.dumps(updated_payload, indent=2) + "\n", encoding="utf-8")
        if sources_changed:
            update_kotlin_instance_lists(new_piped, new_inv, new_audius)

    if not args.dry_run and should_release and args.bump_release:
        old_vc, old_ver = read_current_app_version()
        new_vc = old_vc + 1
        new_ver = bump_patch_version(old_ver)
        apply_version_bump(old_vc, old_ver, new_vc, new_ver, bullets)
        new_version = new_ver
        any_changed = True

    summary = "; ".join(bullets) if bullets else "All music sources are up to date."
    print(f"sources_changed={str(sources_changed).lower()}")
    print(f"newpipe_updated={str(np_updated).lower()}")
    print(f"newpipe_note={np_note}")
    print(f"piped_live={str(piped_live).lower()} piped={new_piped}")
    print(f"invidious_live={str(inv_live).lower()} invidious={new_inv}")
    print(f"audius={new_audius}")
    print(f"should_release={str(should_release).lower()}")
    if new_version:
        print(f"new_version={new_version}")
    print(f"summary={summary}")

    write_github_outputs(
        {
            "changed": str(any_changed).lower(),
            "should_release": str(should_release).lower(),
            "new_version": new_version,
            "summary": summary,
            "extractor_note": np_note,
        }
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
