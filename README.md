# android-app-template

個人向け Android アプリを、Claude Code（または Codex）と GitHub Issue で開発するためのテンプレートです。
コピーしてすぐに `/add-issue`（タスクの起票）と `/run-issue`（タスクの実行）が使えます。

アプリのコードは入っていません。アプリの土台は、初期化のときに起票される最初の Issue から作ります。

## 使い方

### 1. コピーする

GitHub でこのリポジトリの「Use this template」→「Create a new repository」を押すか、次のコマンドを実行します。

```sh
gh repo create <新しいリポジトリ名> --template haruo2177/android-app-template --public --clone
cd <新しいリポジトリ名>
```

### 2. 初期化する

コピーしたリポジトリで Claude Code を開き、次を実行します。

```
/init-factory <アプリ名>
```

アプリ名・何をするアプリか・パッケージ名・対象端末を聞かれるので答えます。終わると次の状態になります。

- `AGENTS.md`（開発ガイド。各スキルが参照するアプリ固有の設定）が埋まる
- この README がアプリの README に置き換わり、設計書 `docs/initial-design.md` の枠ができる
- 最初の Issue「アプリを入れて開くと <アプリ名> の画面が表示される」が起票される

### 3. 開発する

```
/run-issue
```

Issue の一覧からお勧めが示されるので、選ぶと内容に合ったサイクルで最後まで進みます。新しいタスクは `/add-issue <やりたいこと>` で起票します。

## スキル

| スキル | 内容 |
|---|---|
| `/init-factory` | コピー直後の初期化（最初に 1 回だけ） |
| `/add-issue` | タスクを GitHub Issue として起票する |
| `/list-issue` | オープンな Issue を一覧表示する |
| `/run-issue` | Issue を 1 つ選び、内容に応じて下の 4 つのサイクルのどれかで進める |
| `/dev-cycle` | 作るものが決まっているタスク。理解 → 計画 → 計画レビュー → 実装 → コードレビュー → 実機確認 → ドキュメント更新 → コミット → GitHub リリース |
| `/bug-cycle` | 原因が分からない不具合。調査 → 調査レビュー → 修正用 Issue の起票（コードは直さない） |
| `/spike-cycle` | 技術調査・方式選定。調査 → 調査レビュー → 実装用 Issue の起票（コードは変えない） |
| `/flex-cycle` | 上記以外（ドキュメント・依存更新・リファクタ・設定変更など）。必要な工程だけ組んで進める |
| `/understand` `/plan` `/plan-review` `/implement` `/review` | dev-cycle の各フェーズ。単独でも使える |

dev-cycle のユーザー確認は 2 回だけです（タスク理解の後と、実機での動作確認）。それ以外はサブエージェントに任せて自動で進みます。リリースは `v1`, `v2`, ... の整数バージョンで、GitHub リリースに署名済み APK が載ります。

コミット・push には、ユーザーの `~/.claude/skills` にある `git-diff-processor` スキルを使います。

## 必要なもの

- Android Studio（同梱の JBR と Android SDK を使います）
- GitHub CLI（`gh`）。`gh auth login` 済みであること
- Git Bash（スキル内のコマンドは Git Bash で動かします）
- Python 3.7 以上（dev-cycle のフックが使います）
- USB デバッグを有効にした Android 端末（動作確認とリリース版のインストールに使います）

## ビルド

次の 2 つを指定して実行します。

- `JAVA_HOME`: Android Studio 同梱の JBR
- `ANDROID_HOME`: Android SDK の場所。代わりにリポジトリ直下の `local.properties` に `sdk.dir` を書いてもかまいません。どちらもないと「SDK location not found」で失敗します。

Windows の Git Bash で、Android Studio を既定の場所に入れている場合の例:

```sh
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"

./gradlew assembleDebug                    # debug ビルド
./gradlew testDebugUnitTest lintDebug      # テストと lint
./gradlew assembleRelease                  # release ビルド
```

release ビルドの署名には、リポジトリ直下の `keystore.properties` と keystore ファイル `release-keystore.jks` が必要です。どちらもコミットしません。

`keystore.properties` には `storePassword` / `keyAlias` / `keyPassword` を書きます。`storeFile`（keystore のパス）は省略でき、省略すると `release-keystore.jks` が使われます。
