---
name: bug-cycle
description: アプリの不具合を調査し、調査結果を独立レビューしたうえで、必要なら修正用の Issue を add-issue で起票する。コードの修正自体は行わない。ユーザーが「このバグを調べて」等と依頼したとき、または run-issue から原因未特定の不具合報告の Issue で呼ばれたときに使う。
argument-hint: "[#issue-number | 症状の説明]"
---

# bug-cycle

不具合の原因を調査し、修正方針を Issue にするまでのサイクル。**このサイクルではアプリのコードを修正・コミットしない**。修正は起票した Issue を後で `dev-cycle` で実装する。

## Usage

```
/bug-cycle #N           # Issue の不具合を調査（N のみ / Issue URL も可）
/bug-cycle <症状の説明> # Issue なしで調査
```

## 注意事項

- `ScheduleWakeup` は使わない。Agent tool の呼び出しは非同期で、完了は後続ターンの通知として届く（dev-cycle と同じ）
- `Agent` ツールの再呼び出しは別インスタンスになる。ループ時は前回の調査結果・指摘をフルコンテキストで渡す
- ユーザー向け表示はすべて非技術語（関数名・ファイル名・変数名を出さない）。技術的な詳細はサブエージェントへの入力と元 Issue のコメントにのみ使う
- 調査のための一時的なログ追加・検証コードは調査後に必ず元に戻す。作業ツリーを汚したまま終わらない

## Workflow

### Step 0: 対象の特定

- 引数が `#N` / 数字 / Issue URL → `gh issue view <n> --json number,title,body,comments` で取得
- 引数が自由文 → そのまま症状として扱う（Issue 番号なし）
- 引数なし → 何を調べるかユーザーに質問する

### Step 1: 調査（General-Purpose Agent）

**general-purpose** エージェントに以下を調査させる:

- **再現条件**: どの操作・どの端末状態（画面の向き、画面ロック、ネットワーク、権限の有無、Android バージョン・メーカー差など）で起きるか。可能なら以下で実際に再現する:
  - 単体テスト: `app/src/test` に再現テストを書き、`ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew :app:testDebugUnitTest` で実行する（テストは調査後に削除するか、Step 5 の調査記録に「追加すべきテスト」として記載する）
  - 実機: 接続中の端末があれば、`export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb devices` でシリアルを確認し、`export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb -s <シリアル> logcat` や `export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb -s <シリアル> shell dumpsys window` / `export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb -s <シリアル> shell dumpsys package <パッケージ名>`（パッケージ名は AGENTS.md の「アプリ固有の設定」）で状態を確認する（Bash ツールは呼び出し間で環境変数を引き継がないため、PATH の設定は各 adb コマンドと同じコマンド内で行う）（端末へのインストールが必要な場合はユーザーに一言断ってから行う）
- **原因**: 該当コードの `file:line`、なぜその挙動になるのか
- **影響範囲**: 同じ原因で他に壊れている機能はないか
- **修正方針案**: 1〜2 案。それぞれの変更対象・リスク
- **確度**: 原因が確定か推定か。推定ならその根拠と、確定させるために足りない情報
- AGENTS.md、`docs/initial-design.md`（存在する場合）と `app/src/` を参照する

### Step 2: 調査結果レビュー（General-Purpose Agent — 別インスタンス）

**別の general-purpose** エージェントに Step 1 の調査結果を独立レビューさせる:

- 症状の説明と調査結果のみを渡し、調査エージェントの推論過程は渡さない
- 該当コードを自分で読み、以下を確認する:
  - 原因の特定は正しいか（症状をすべて説明できるか、別の原因の可能性はないか）
  - 再現条件に漏れはないか（Android バージョン差・メーカー独自の挙動を含む）
  - 修正方針は根本原因に対処しているか（対症療法になっていないか）
  - 影響範囲の見落とし

指摘があれば Step 1 に戻り、新しい調査エージェントに前回結果＋指摘を渡して再調査する。**ループ上限は最大 3 回**。収束しない場合は非技術語で状況を報告し、ユーザーに判断を仰ぐ。

### Step 3: 調査結果の報告（BLOCKING）

ユーザー向けに非技術語で以下を表示する:

- **何が起きているか** — 症状と、どういう操作で起きるか
- **なぜ起きているか** — 原因を画面・操作の言葉で
- **直し方の方針** — 直すと何がどう変わるか、他への影響
- **確度** — 原因が確定しているか、推定か

その後 AskUserQuestion で次の対応を選んでもらう:

- **修正用の Issue を作る**（推奨。原因が特定でき修正が必要な場合）
- **再調査する**（追加で調べてほしい観点を聞いて Step 1 へ）
- **対応不要**（仕様通り・再現しない等）

### Step 4: 調査結果の記録

元 Issue がある場合、調査結果をコメントとして残す（技術的な詳細を含めてよい）:

```bash
gh issue comment <n> --body-file <tmpfile>
```

コメントには再現条件・原因（`file:line`）・修正方針・追加すべきテストを含める。修正を担当する dev-cycle はこのコメントを読んで計画を立てる。

### Step 5: 修正用 Issue の起票

「修正用の Issue を作る」が選ばれた場合、Skill ツールで `add-issue` を呼び、その手順（確認ステップ含む）に従って起票する。渡す内容:

- **タイトル**: 修正後の状態をユーザー価値で表す（例: 「画面を回転しても入力中の文字が消えない」）
- **背景**: 元 Issue の症状（ユーザーが困っていること）
- **ユーザー視点での変更内容・完了条件**: 直ると何がどう変わるか
- 本文末尾に `関連: #<元 Issue 番号>`（技術的な原因・修正方針は Step 4 のコメントにあるため、新 Issue の本文には書かない。add-issue のルールに従う）

起票後、元 Issue は `gh issue close <n> --comment "調査完了。修正は #<新 Issue 番号> で対応します"` でクローズする。「対応不要」が選ばれた場合は理由をコメントして `gh issue close <n> --reason "not planned"` でクローズする。「再調査」以外で元 Issue をオープンのまま残さない。

### Step 6: 後片付け

`git status` で作業ツリーを確認し、調査中に加えた一時的な変更（ログ出力・再現テスト・検証スクリプト）があれば元に戻す。このサイクルではコミットしない。

### Step 7: 終了表示

最後に必ず以下を **単独行** で表示する:

```
bug-cycle スキルを終了します
```
