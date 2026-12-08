#!/usr/bin/env bash
# Reviewed backup and restore drill script for future Fedora Julang deployment ([SV015], [SEC021]).
# Usage:
#   ./backup-restore.sh backup <data_dir> <backup_dir>
#   ./backup-restore.sh verify <archive_path>
#   ./backup-restore.sh restore <archive_path> <target_dir>

set -euo pipefail

cmd="${1:-}"
case "$cmd" in
  backup)
    data_dir="${2:?data_dir required}"
    backup_dir="${3:?backup_dir required}"
    mkdir -p "$backup_dir"
    chmod 700 "$backup_dir"
    ts="$(date -u +%Y%m%dT%H%M%SZ)"
    out="${backup_dir}/julang-data-${ts}.tar.gz"
    tar -C "$data_dir" -czf "$out" .
    chmod 600 "$out"
    sha256sum "$out" > "${out}.sha256"
    echo "Backup written: ${out}"
    ;;
  verify)
    archive="${2:?archive_path required}"
    sha256sum -c "${archive}.sha256"
    tar -tzf "$archive" >/dev/null
    echo "Backup archive integrity OK: ${archive}"
    ;;
  restore)
    archive="${2:?archive_path required}"
    target_dir="${3:?target_dir required}"
    sha256sum -c "${archive}.sha256"
    mkdir -p "$target_dir"
    chmod 700 "$target_dir"
    tar -C "$target_dir" -xzf "$archive"
    echo "Restored to: ${target_dir}"
    ;;
  *)
    echo "Usage: $0 {backup|verify|restore} ..." >&2
    exit 2
    ;;
esac
