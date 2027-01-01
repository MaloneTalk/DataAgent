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
    versions = []
    page = 1
    while True:
        raw = gh(
            "api",
            f"orgs/{OWNER}/packages/container/{package}/versions?per_page=100&page={page}",
        )
        batch = json.loads(raw)
        versions.extend(batch)
        if len(batch) < 100:
            return versions
        page += 1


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


def manifest_children(package, digest):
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
    children = []
    for manifest in document.get("manifests", []):
        platform = manifest.get("platform") or {}
        annotations = manifest.get("annotations") or {}
        if (
            annotations.get("vnd.docker.reference.type")
            == "attestation-manifest"
            or platform.get("architecture") == "unknown"
        ):
            arch = "attestation"
        else:
            parts = [
                platform.get("os") or "unknown",
                platform.get("architecture") or "unknown",
            ]
            if platform.get("variant"):
                parts.append(platform["variant"])
            arch = "/".join(parts)
        children.append((manifest["digest"], arch))
    return children


def resolve_children(package, tagged, label):
    mapping = {}
    ok = True
    for v in tagged:
        try:
            mapping[v["id"]] = manifest_children(package, v["name"])
        except (subprocess.CalledProcessError, ValueError, KeyError) as exc:
            mapping[v["id"]] = []
            ok = False
            print(
                f"::warning::cannot resolve child manifests of {label} "
                f"{package} version {v['id']} ({v['name']}): {exc}"
            )
    return mapping, ok


def main():
    raw_days = os.environ.get("RETENTION_DAYS", "30").strip()
    if not raw_days.isdigit():
        print(f"::error::retention_days must be a non-negative integer: {raw_days}")
        sys.exit(1)
    retention_days = int(raw_days)
    dry_run = os.environ.get("DRY_RUN", "true") == "true"
    cutoff = datetime.now(timezone.utc) - timedelta(days=retention_days)

    summary = []

    def emit(line):
        print(line)
        summary.append(line)

    emit(f"### Image cleanup ({'dry run' if dry_run else 'delete'})")
    emit(f"- Retention: {retention_days} days")
    emit(f"- Cutoff: {cutoff.isoformat()}")
    emit("")
    failures = []

    for package in PACKAGES:
        versions = list_versions(package)
        kept_tagged = []
        tagged_delete = []
        untagged_all = {}

        for v in versions:
            tags = tags_of(v)
            old = created_at(v) < cutoff
            if not tags:
                untagged_all[v["name"]] = v
            elif any(is_kept_tag(t) for t in tags) or not old:
                kept_tagged.append(v)
            else:
                tagged_delete.append(v)

        kept_children, kept_resolve_ok = resolve_children(
            package, kept_tagged, "kept"
        )
        delete_children, _ = resolve_children(package, tagged_delete, "disposable")

        # Any child manifest referenced by a kept tagged version must survive;
        # if resolution failed, skip untagged deletion entirely to stay safe.
        protected = set()
        child_parent = {}
        for v in kept_tagged:
            for digest, arch in kept_children.get(v["id"], []):
                protected.add(digest)
                child_parent[digest] = (v, "keep", arch)
        for v in tagged_delete:
            for digest, arch in delete_children.get(v["id"], []):
                child_parent.setdefault(digest, (v, "delete", arch))

        untagged_action = {}
        for digest, v in untagged_all.items():
            old = created_at(v) < cutoff
            # If a kept version's children could not be resolved, treat every
            # untagged manifest as kept so nothing referenced can be removed.
            if digest in protected or not old or not kept_resolve_ok:
                untagged_action[digest] = "keep"
            else:
                untagged_action[digest] = "delete"

        kept_groups = {v["id"]: [] for v in kept_tagged}
        delete_groups = {v["id"]: [] for v in tagged_delete}
        orphans = []
        for digest, v in untagged_all.items():
            action = untagged_action[digest]
            parent_info = child_parent.get(digest)
            placed = False
            if parent_info:
                parent, side, arch = parent_info
                if side == "keep" and action == "keep":
                    kept_groups[parent["id"]].append((v, arch))
                    placed = True
                elif side == "delete" and action == "delete":
                    delete_groups[parent["id"]].append((v, arch))
                    placed = True
            if not placed:
                arch = parent_info[2] if parent_info else "unknown"
                orphans.append((action, v, arch))

        kept_untagged = sum(1 for a in untagged_action.values() if a == "keep")
        delete_untagged = sum(1 for a in untagged_action.values() if a == "delete")
        total_delete = len(tagged_delete) + delete_untagged
        emit(
            f"**{package}**: total {len(versions)}, "
            f"keep {len(versions) - total_delete} "
            f"({len(kept_tagged)} tagged + {kept_untagged} untagged), "
            f"{'would delete' if dry_run else 'deleting'} {total_delete} "
            f"({len(tagged_delete)} tagged + {delete_untagged} untagged)"
        )

        emit("  kept:")
        if not kept_tagged:
            emit("    (none)")
        for v in sorted(kept_tagged, key=created_at):
            tags = tags_of(v)
            label = ", ".join(tags) if tags else "(untagged)"
            emit(f"    - [{v['id']}] {label} {v['created_at']}")
            for child, arch in sorted(kept_groups[v["id"]], key=lambda x: created_at(x[0])):
                emit(
                    f"      - [{child['id']}] untagged {arch} {child['created_at']}"
                )

        emit("  to delete:")
        if not tagged_delete:
            emit("    (none)")
        for v in sorted(tagged_delete, key=created_at):
            tags = tags_of(v)
            label = ", ".join(tags) if tags else "(untagged)"
            emit(f"    - [{v['id']}] {label} {v['created_at']}")
            for child, arch in sorted(delete_groups[v["id"]], key=lambda x: created_at(x[0])):
                emit(
                    f"      - [{child['id']}] untagged {arch} {child['created_at']}"
                )

        if orphans:
            emit("  orphan untagged:")
            for action, v, arch in sorted(
                orphans, key=lambda x: created_at(x[1])
            ):
                emit(
                    f"    - [{v['id']}] {action} untagged {arch} {v['created_at']}"
                )
        emit("")

        delete_targets = tagged_delete + [
            v
            for digest, v in untagged_all.items()
            if untagged_action[digest] == "delete"
        ]
        if dry_run:
            continue
        for v in sorted(delete_targets, key=created_at):
            tags = tags_of(v)
            label = ", ".join(tags) if tags else "(untagged)"
            detail = (
                f"{package} version {v['id']} {label} "
                f"{v['created_at']} {v['name'][:19]}"
            )
            try:
                gh(
                    "api",
                    "-X",
                    "DELETE",
                    f"orgs/{OWNER}/packages/container/{package}/versions/{v['id']}",
                )
                print(f"  deleted: {detail}")
            except subprocess.CalledProcessError as exc:
                print(f"::error::failed to delete {detail}: {exc.stderr.strip()}")
                failures.append(f"{package}:{v['id']}")

    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as fh:
            fh.write("\n".join(summary) + "\n")

    if failures:
        print(f"::error::{len(failures)} version(s) failed to delete: {failures}")
        sys.exit(1)


if __name__ == "__main__":
    main()
