import json
import os
import re
import subprocess
import sys
from datetime import datetime, timedelta, timezone

OWNER = "MaloneTalk"
REGISTRY = "ghcr.io"
PACKAGES = [
    "data-agent-backend",
    "data-agent-mysql",
    "data-agent-frontend",
]
# Only standard release versions and current channel pointers survive any age;
# every other non-standard tag is disposable.
KEEP_TAGS = {"latest", "dev", "pr"}
RELEASE_TAG = re.compile(r"^\d+\.\d+\.\d+$")


def run(cmd):
    return subprocess.run(cmd, check=True, capture_output=True, text=True)


def gh(*args):
    return run(["gh", *args]).stdout


def list_versions(package):
    raw = gh(
        "api",
        "--paginate",
        "--slurp",
        f"orgs/{OWNER}/packages/container/{package}/versions?per_page=100",
    )
    versions = []
    for page in json.loads(raw):
        versions.extend(page)
    return versions


def tags_of(version):
    return [
        t.lower()
        for t in (version.get("metadata") or {})
        .get("container", {})
        .get("tags", [])
    ]


def is_kept_tag(tag):
    return tag in KEEP_TAGS or RELEASE_TAG.match(tag)


def created_at(version):
    return datetime.fromisoformat(version["created_at"].replace("Z", "+00:00"))


def referenced_digests(package, digest):
    raw = run(
        [
            "docker",
            "buildx",
            "imagetools",
            "inspect",
            "--raw",
            f"{REGISTRY}/{OWNER.lower()}/{package}@{digest}",
        ]
    ).stdout
    document = json.loads(raw)
    return {m["digest"] for m in document.get("manifests", [])}


def main():
    raw_days = os.environ.get("RETENTION_DAYS", "30").strip()
    if not raw_days.isdigit():
        print(f"::error::retention_days must be a non-negative integer: {raw_days}")
        sys.exit(1)
    retention_days = int(raw_days)
    dry_run = os.environ.get("DRY_RUN", "true") == "true"
    cutoff = datetime.now(timezone.utc) - timedelta(days=retention_days)

    summary = [
        f"### Image cleanup ({'dry run' if dry_run else 'delete'})",
        f"- Retention: {retention_days} days",
        f"- Cutoff: {cutoff.isoformat()}",
        "",
    ]
    failures = []

    for package in PACKAGES:
        versions = list_versions(package)
        tagged_delete = []
        untagged_old = []
        recent_untagged = []
        # Every tagged version that survives this run (regardless of age) may
        # reference child manifests that must never be deleted, including when
        # a multi-arch push straddles the retention cutoff.
        kept_tagged = []

        for v in versions:
            tags = tags_of(v)
            old = created_at(v) < cutoff
            if not tags:
                if old:
                    untagged_old.append(v)
                else:
                    recent_untagged.append(v)
            elif any(is_kept_tag(t) for t in tags) or not old:
                kept_tagged.append(v)
            else:
                tagged_delete.append(v)

        protected = set()
        resolve_ok = True
        for v in kept_tagged:
            try:
                protected |= referenced_digests(package, v["name"])
            except (subprocess.CalledProcessError, ValueError, KeyError) as exc:
                resolve_ok = False
                print(
                    f"::warning::cannot resolve child manifests of kept "
                    f"{package} version {v['id']} ({v['name']}): {exc}"
                )

        untagged_delete = []
        skipped_untagged = []
        for v in untagged_old:
            if resolve_ok and v["name"] not in protected:
                untagged_delete.append(v)
            else:
                skipped_untagged.append(v)

        line = (
            f"**{package}**: total {len(versions)}, "
            f"keep {len(versions) - len(tagged_delete) - len(untagged_delete)}, "
            f"{'would delete' if dry_run else 'deleting'} "
            f"{len(tagged_delete)} tagged + {len(untagged_delete)} untagged"
        )
        print(line)
        if skipped_untagged:
            print(
                f"  skip {len(skipped_untagged)} untagged version(s) "
                f"referenced by kept tags"
            )
        summary.append(f"- {line}")
        print(f"  kept tagged ({len(kept_tagged)}):")
        summary.append(f"  kept tagged ({len(kept_tagged)}):")
        for v in sorted(kept_tagged, key=created_at):
            tags = tags_of(v)
            label = ", ".join(tags) if tags else "(untagged)"
            summary.append(f"    - `{v['id']}` {label} {v['created_at']}")
            print(
                f"    keep: {package} version {v['id']} {label} "
                f"{v['created_at']}"
            )
        kept_untagged = len(recent_untagged) + len(skipped_untagged)
        print(f"  kept untagged ({kept_untagged})")
        summary.append(f"  kept untagged ({kept_untagged})")

        def process_delete(label, items):
            if not items:
                return
            print(f"  delete {label} ({len(items)}):")
            summary.append(f"  delete {label} ({len(items)}):")
            for v in sorted(items, key=created_at):
                tags = tags_of(v)
                tag_label = ", ".join(tags) if tags else "(untagged)"
                detail = (
                    f"{package} version {v['id']} {tag_label} "
                    f"{v['created_at']} {v['name'][:19]}"
                )
                summary.append(
                    f"    - `{v['id']}` {tag_label} {v['created_at']}"
                )
                if dry_run:
                    print(f"    would delete: {detail}")
                    continue
                try:
                    gh(
                        "api",
                        "-X",
                        "DELETE",
                        f"orgs/{OWNER}/packages/container/{package}/versions/{v['id']}",
                    )
                    print(f"    deleted: {detail}")
                except subprocess.CalledProcessError as exc:
                    print(f"::error::failed to delete {detail}: {exc.stderr.strip()}")
                    failures.append(f"{package}:{v['id']}")

        process_delete("tagged", tagged_delete)
        process_delete("untagged", untagged_delete)

    with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as fh:
        fh.write("\n".join(summary) + "\n")

    if failures:
        print(f"::error::{len(failures)} version(s) failed to delete: {failures}")
        sys.exit(1)


if __name__ == "__main__":
    main()
