---
name: review
description: コードレビュー（静的解析・ビルド含む）を実行する
argument-hint: [対象の説明（省略時はgit diffの変更全体）]
allowed-tools: Bash(git diff*) Bash(git log*) Bash(git status*) Bash(*gradlew*) Bash(*lint*)
---

# コードレビュー

## 実行方式（重要）

この手順（1〜3）は、呼び出し元エージェントが直接実行するのではなく、**Agent tool でサブエージェント（subagent_type: general-purpose）を1つ起動し、そのサブエージェントに実行させること**。サブエージェントは会話の文脈を引き継がないため、プロンプトには下記の「対象:」の内容に加え、このファイルの手順・出力フォーマットをそのまま含めること。

サブエージェントの完了通知を受け取ったら、呼び出し元（メインエージェント）はその報告内容を**要約してユーザーに提示**すること（生の出力をそのまま貼り付けない）。

変更されたコードをレビューしてください。

**対象:** $ARGUMENTS

## 手順

### 1. 変更差分の確認
`git diff` で変更内容を確認してください。引数が指定されていない場合は、直近の未コミット変更またはHEADコミットの差分を対象とします。

### 2. 静的解析とビルド
リポジトリ直下に `gradlew` がまだない場合（アプリの土台を作る前）は手順2・2.5を省略し、出力の「ビルド結果」に「省略（Gradle プロジェクト未作成）」と書く。

以下を並列で実行してください:

```bash
# ビルド確認
ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" \
./gradlew assembleDebug

# Lint実行
ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" \
./gradlew lintDebug
```

上の2つが終わったら、releaseビルドも実行してください（release版はコードを圧縮するため、debugビルドでは出ない失敗を検出する）:

```bash
ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" \
./gradlew assembleRelease
```

署名用の鍵ファイル（`keystore.properties` / `release-keystore.jks`）がなく `validateSigningRelease` で失敗する環境では、代わりに `./gradlew :app:minifyReleaseWithR8`（コード圧縮だけを実行。署名は不要）を実行し、出力の「ビルド結果」にその旨を書く。

### 2.5 単体テスト

`app/src/test` 配下にテストがある場合は単体テストも実行すること:

```bash
ANDROID_HOME="$LOCALAPPDATA/Android/Sdk" JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" \
./gradlew :app:testDebugUnitTest
```

### 3. コードレビュー

変更差分を読み、以下の観点でレビューしてください:

**正確性:**
- ロジックにバグがないか
- null安全性は確保されているか
- エッジケースの処理（空リスト、境界値、0除算等）

**設計:**
- 既存のアーキテクチャパターンに沿っているか
- 責務の分離は適切か（AGENTS.md の「技術スタック・アーキテクチャ」に沿っているか）
- 状態管理は正しいか（状態の更新漏れ・不要な再描画）

**パフォーマンス:**
- 不要な再描画（Compose の recomposition 等）が発生しないか
- メモリリークの可能性（コルーチンスコープ、コールバック）
- 重い処理がメインスレッドで実行されていないか

**セキュリティ:**
- ハードコードされた認証情報がないか
- 入力値のバリデーション

**アプリ固有:**
- AGENTS.md の「アプリ固有のレビュー観点」に挙げられた項目（記載がなければ省略）

**Androidベストプラクティス:**
- ライフサイクル対応（Compose なら `collectAsStateWithLifecycle`、`remember` / `derivedStateOf` の適切な使用等）

### 4. 出力フォーマット

```
## ビルド結果
- assembleDebug: ✅ 成功 / ❌ 失敗（エラー内容）
- lintDebug: ✅ 成功 / ⚠️ 警告あり / ❌ 失敗（エラー内容）
- assembleRelease: ✅ 成功 / ❌ 失敗（エラー内容）

## レビュー結果: ✅ 問題なし / ⚠️ 軽微な指摘あり / ❌ 要修正

## 指摘事項
- 【重大】（あれば: ファイル:行番号 — 内容）
- 【軽微】（あれば: ファイル:行番号 — 内容）

## 良い点
- （あれば記述）
```
