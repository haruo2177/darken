---
name: list-issue
description: オープンな GitHub Issue を番号の昇順で一覧表示する
---

# Issue 一覧表示

オープンな GitHub Issue を番号の昇順で、番号とタイトルだけの表として表示してください。

## 手順

1. 以下のコマンドで Issue を取得する（`gh issue list` に `--sort` フラグはないため `--jq` でソートする）:
   ```bash
   gh issue list --state open --limit 1000 --json number,title --jq 'sort_by(.number) | .[] | "\(.number)\t\(.title)"'
   ```
2. 結果を以下の Markdown 表で出力する:

   | # | タイトル |
   |---|---------|
   | 12 | ... |

3. Issue が0件の場合は「オープンな Issue はありません」と表示する

## 注意事項

- 表には番号とタイトル以外の列（ラベル・担当者・日付等）を含めない
- 表以外の補足説明は付けない
