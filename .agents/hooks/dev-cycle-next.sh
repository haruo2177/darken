#!/usr/bin/env bash
# dev-cycle の自動遷移フェーズで、次の Skill/アクションを促す PostToolUse hook。
# Claude Code と Codex の両方から呼び出す共有実装。
set -euo pipefail

PY=()
for cand_str in "python3" "python" "py -3"; do
  read -r -a cand <<<"$cand_str"
  if [ "${cand[0]}" = "py" ] && ! command -v py >/dev/null 2>&1; then
    continue
  fi
  if "${cand[@]}" -c 'import sys; sys.exit(0 if sys.version_info >= (3,7) else 1)' </dev/null >/dev/null 2>&1; then
    PY=("${cand[@]}")
    break
  fi
done

if [ "${#PY[@]}" -eq 0 ]; then
  # exit 0 だと失敗が黙って隠れる。exit 1 は Claude Code では非ブロッキングエラー（記録され作業は継続）。
  # exit 2（ブロッキング）にはしない。
  echo "dev-cycle-next.sh: Python 3.7+ が見つからない（python3/python/py を確認）" >&2
  exit 1
fi

exec "${PY[@]}" -c '
import json
import sys

sys.stdout.reconfigure(encoding="utf-8")
sys.stdin.reconfigure(encoding="utf-8")

try:
    payload = json.load(sys.stdin)
except Exception:
    sys.exit(0)

tool_input = payload.get("tool_input") or {}
skill = tool_input.get("skill") or tool_input.get("name") or payload.get("skill")
if not skill:
    sys.exit(0)

mapping = {
    "plan": (
        "【dev-cycle 実行中の場合のみ適用】フェーズ2（実装計画）が完了した。"
        "**同一ターン内で続けて Skill(plan-review) を呼び出してフェーズ3（計画レビュー）を実行すること**。"
        "応答を「フェーズ3に進みます」等の予告文だけで終わらせてはならない。"
        "dev-cycle 外で /plan を単独実行した場合はこの指示を無視してよい。"
    ),
    "plan-review": (
        "【dev-cycle 実行中の場合のみ適用】フェーズ3（計画レビュー）が完了した。"
        "**レビュー結果がOKの場合は同一ターン内で続けて Skill(implement) を呼び出してフェーズ4（実装）を実行すること**。"
        "要修正の場合は Skill(plan) に差し戻すこと。"
        "いずれにせよ同一ターン内で Skill 呼び出しを継続せよ。"
        "dev-cycle 外で /plan-review を単独実行した場合はこの指示を無視してよい。"
    ),
    "implement": (
        "【dev-cycle 実行中の場合のみ適用】フェーズ4（実装）が完了した。"
        "**同一ターン内で続けて Skill(review) を呼び出してフェーズ5（コードレビュー）を実行すること**。"
        "dev-cycle 外で /implement を単独実行した場合はこの指示を無視してよい。"
    ),
    "review": (
        "【dev-cycle 実行中の場合のみ適用】フェーズ5（コードレビュー）が完了した。"
        "**レビュー結果がOKの場合は同一ターン内でフェーズ6（インストール・動作確認）に進み、"
        "Bash で gradle installRelease を実行すること**。"
        "要修正の場合は Skill(implement) に差し戻す。"
        "dev-cycle 外で /review を単独実行した場合はこの指示を無視してよい。"
    ),
    "git-diff-processor": (
        "【dev-cycle 実行中の場合のみ適用】フェーズ11（コミット・push）が完了した。"
        "**同一ターン内で続けてフェーズ12（GitHubリリース）の作業を実行すること**: "
        "バージョン更新コミット→ installRelease→（AGENTS.md に記載があれば）権限の再付与→ git tag→ gh release create→ Issue クローズ。"
        "dev-cycle 外での単独実行時はこの指示を無視してよい。"
    ),
}

ctx = mapping.get(skill)
if not ctx:
    sys.exit(0)

print(json.dumps({
    "hookSpecificOutput": {
        "hookEventName": "PostToolUse",
        "additionalContext": ctx,
    }
}, ensure_ascii=False))
'
