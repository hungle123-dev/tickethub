#!/usr/bin/env bash
# Kiểm tra dòng đầu của commit message (hoặc tiêu đề PR) theo Conventional Commits.
# Quy ước chi tiết: docs/adr/0001-branching-strategy.md
#
# Dùng:  scripts/check-commit-msg.sh <file-chứa-message>
# Được gọi bởi .githooks/commit-msg (máy cá nhân) và .github/workflows/pr-title.yml (CI).
set -euo pipefail

if [[ $# -ne 1 || ! -f "$1" ]]; then
  echo "Dùng: $0 <file-chứa-message>" >&2
  exit 2
fi

# Dòng đầu tiên không rỗng và không phải comment của git
header=$(grep -v '^#' "$1" | sed '/^[[:space:]]*$/d' | head -n 1 | tr -d '\r')

# Bỏ qua message do git tự sinh
if [[ "$header" =~ ^(Merge\ |Revert\ \"|fixup!\ |squash!\ |amend!\ ) ]]; then
  exit 0
fi

types='feat|fix|docs|style|refactor|perf|test|build|ci|chore|revert'
pattern="^(${types})(\([a-z0-9][a-z0-9-]*\))?!?: [^A-Z[:space:]].*[^.[:space:]]$"
max_length=72

fail() {
  cat >&2 <<EOF
✗ Commit message không đúng Conventional Commits: $1

  Nhận được: "$header"

  Định dạng: <type>(<scope>): <mô tả>
    type : ${types//|/, }
    scope: tùy chọn, chữ thường, ví dụ seat, booking, cli
    mô tả: thể mệnh lệnh, không viết hoa chữ đầu, không có dấu chấm cuối
    dòng đầu tối đa ${max_length} ký tự

  Ví dụ:
    feat(seat): add seat hold with TTL
    fix(booking): reject confirm on expired hold
    docs: add ADR-0001 branching strategy

  Xem: docs/adr/0001-branching-strategy.md
EOF
  exit 1
}

[[ -n "$header" ]] || fail "message rỗng"
[[ ${#header} -le $max_length ]] || fail "dòng đầu dài ${#header} ký tự (tối đa ${max_length})"
[[ "$header" =~ $pattern ]] || fail "sai định dạng"

exit 0
