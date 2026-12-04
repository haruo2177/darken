#!/usr/bin/env bash
# ビルド＆インストールの所要時間を計測・記録し、過去の実績と比較する。
#
# 使い方:
#   bash .claude/skills/dev-cycle/build-timer.sh <種別> <issue番号> <バージョン or -> -- <コマンド...>
# 種別（同じ種別どうしで比較する。スクリプトは値を検査しない）:
#   release-check … dev-cycle フェーズ6（動作確認用の installRelease。直前のレビューでビルド済みのため主にインストール時間）
#   release       … dev-cycle フェーズ12（バージョン更新後の installRelease。R8 が再実行される）
#   debug         … 手動で debug 版を入れるとき
# 例:
#   ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" \
#   bash .claude/skills/dev-cycle/build-timer.sh release-check 46 - -- ./gradlew installRelease -Pandroid.inject.device.serial=XXXX
#
# 記録先: .claude/build-times.csv（端末固有の値なので .git/info/exclude で除外し、コミットしない）
# 比較: 同じ種別の直近5件（成功のみ）の中央値と比べ、1.5倍以上かつ30秒以上長ければ SLOWER と表示する。
# コマンドの終了コードをそのまま返す。

set -u

if [ $# -lt 5 ] || [ "$4" != "--" ]; then
  echo "usage: $0 <release-check|release|debug> <issue> <version|-> -- <command...>" >&2
  exit 2
fi

kind="$1"; issue="$2"; version="$3"; shift 4

repo_root="$(git rev-parse --show-toplevel)"
log="$repo_root/.claude/build-times.csv"
exclude="$repo_root/.git/info/exclude"

if [ ! -f "$log" ]; then
  echo "timestamp,kind,issue,version,seconds,result" > "$log"
fi
if ! grep -qx '/.claude/build-times.csv' "$exclude" 2>/dev/null; then
  echo '/.claude/build-times.csv' >> "$exclude"
fi

start=$(date +%s)
"$@"
status=$?
end=$(date +%s)
secs=$((end - start))

result=success
[ $status -ne 0 ] && result=fail

# 比較対象（今回の行を追記する前の、同種別・成功の直近5件）
prev=$(awk -F, -v k="$kind" 'NR>1 && $2==k && $6=="success" {print $5}' "$log" | tail -n 5)

echo "$(date '+%Y-%m-%dT%H:%M:%S'),$kind,$issue,$version,$secs,$result" >> "$log"

echo ""
echo "=== BUILD TIMER ==="
echo "kind=$kind result=$result seconds=$secs"
if [ "$result" != "success" ]; then
  echo "verdict=N/A (failed run; not compared)"
elif [ -z "$prev" ]; then
  echo "verdict=NO_HISTORY (first $kind record)"
else
  n=$(echo "$prev" | wc -l | tr -d ' ')
  median=$(echo "$prev" | sort -n | awk '{a[NR]=$1} END {if (NR%2) print a[(NR+1)/2]; else print int((a[NR/2]+a[NR/2+1])/2)}')
  echo "previous_median=${median}s (last $n successful $kind runs: $(echo $prev | tr ' ' ','))"
  if [ "$secs" -ge $((median * 3 / 2)) ] && [ "$secs" -ge $((median + 30)) ]; then
    echo "verdict=SLOWER"
  else
    echo "verdict=OK"
  fi
fi
echo "log=$log"

exit $status
