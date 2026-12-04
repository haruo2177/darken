---
name: init-factory
description: テンプレートからコピーした直後のリポジトリを、自分のアプリ用に初期化する（アプリ名・パッケージ名・対象端末の設定、README と設計書の枠づくり、最初の Issue の起票）。ユーザーが /init-factory を実行したときだけ使う。
argument-hint: "[アプリ名]"
disable-model-invocation: true
---

# init-factory

テンプレート（android-app-template）からコピーしたリポジトリを、新しいアプリのリポジトリとして使える状態にする。**このスキルではアプリのコード（Gradle プロジェクト・ソースコード）を作らない。** アプリの土台は、最後に起票する最初の Issue を `/run-issue` で進めて作る。

## 注意事項

- ユーザー向けの説明は平易な言葉で書く。ファイル名などは必要なときだけ出す
- パスワード・署名鍵などの秘密情報をチャットで聞かない。コミットもしない
- `ScheduleWakeup` は使わない

## Workflow

### Step 0: 前提の確認

以下を確認し、問題があればユーザーに伝えて止まる。

1. `AGENTS.md` に「（未設定）」が残っているか。残っていなければ初期化済みなので、その旨を伝えて終了する
2. `git remote get-url origin` でリモートを確認する
   - リモートがテンプレート自身（末尾が `/android-app-template` または `/android-app-template.git`）の場合は、「テンプレート自体は初期化しない。GitHub の『Use this template』または `gh repo create <名前> --template <テンプレート> --clone` でコピーしてから実行する」と伝えて終了する
   - リモートがない場合は、GitHub にリポジトリを作るか AskUserQuestion で聞く（public / private も聞く）。作る場合は `gh repo create <リポジトリ名> --<public|private> --source . --remote origin` を実行する。作らない場合、`/add-issue` と `/run-issue` は GitHub Issue を使うため動かないことを伝えて続ける
3. `gh auth status` で GitHub にログイン済みか確認する。未ログインなら `! gh auth login` を実行してもらう

### Step 1: アプリの情報を聞く

以下をユーザーに聞く（引数にアプリ名があればそれを使う）。分かっているものは推奨値を示して確認だけにする。

| 項目 | 推奨値・聞き方 |
|---|---|
| アプリ名（表示名） | 例: `PicPick`。日本語でもよい |
| 概要 | 何をするアプリか 1〜3 文。誰の何を解決するか |
| パッケージ名 | `io.github.<GitHub ユーザー名>.<アプリ名を小文字英数字にしたもの>`（ユーザー名は `gh api user --jq .login`）。英小文字・数字・`.` のみ、各区切りは英字で始める |
| 対象端末 | 接続中の端末があれば `export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb devices` と `adb -s <シリアル> shell getprop ro.product.model` / `ro.build.version.release` / `ro.build.version.sdk` でモデル名と Android バージョンを取得し、「<モデル名>（Android <版> / API <SDK>）のスマホ 1 台」を推奨値にする |
| 技術スタック | `AGENTS.md` の「技術スタック・アーキテクチャ」のままでよいか。変えたい点があれば聞く |

概要（何を作るか）が決まっていない場合は推測で埋めず、ユーザーに聞く。

### Step 2: ファイルの書き換え

1. **`AGENTS.md`**
   - 見出しの「（未設定）」をアプリ名にする
   - 冒頭の「このリポジトリはテンプレートから作られた直後です」の引用ブロックを削除する
   - 「アプリ固有の設定」の表を埋める
   - 技術スタックの変更があれば反映する
2. **`README.md`** を、テンプレートの説明からアプリの README に書き換える。構成:
   - `# <アプリ名>` と概要
   - 「まだ開発を始めたばかりで、アプリのコードはありません。」の一文（最初の機能がリリースされたら dev-cycle のドキュメント更新で書き換わる）
   - 「## 開発の進め方」: `/add-issue` で起票、`/run-issue` で着手、の 2 行
   - 「## ビルド」: テンプレートの README の「ビルド」節をそのまま移す
3. **`docs/initial-design.md`** を作る（仕様とアーキテクチャの基準。以降のサイクルが参照し、更新していく）。構成:
   - `# <アプリ名> 初期設計書` と「本書は <アプリ名> の仕様とアーキテクチャの基準であり、以降の開発はすべて本書を参照する。」
   - `## 1. 目的` — 概要と、解決したいこと
   - `## 2. 前提・対象端末` — 対象端末。スコープ外（タブレット等）があれば
   - `## 3. 機能` — 「未定。Issue ごとに追記する。」
   - `## 4. アーキテクチャ` — 「`AGENTS.md` の『技術スタック・アーキテクチャ』に従う。」
   - `## 5. 権限` — 「なし（必要になったら追記する）」
   - `## 6. 運用ルール` — 「日常で使うのは GitHub リリースの release 版。release 版ではコードを圧縮する（R8）ため、開発中の動作確認も release 版を端末に入れて行う。debug 版はビルド・lint・単体テスト用で、通常の流れでは端末に入れない（署名が違うため、入れ替えるにはアンインストールが必要で、アプリの設定と許可が消える）。」

### Step 3: release 署名鍵の確認

dev-cycle の動作確認（フェーズ6）と最後の GitHub リリースでは、リポジトリ直下の `keystore.properties` と `release-keystore.jks` で署名した release 版を使う（どちらも `.gitignore` 済みでコミットしない）。

- 両方あれば何もしない
- ない場合は、ユーザーに次のどちらかを案内する（今すぐでなくてよい。最初の動作確認までに用意すればよい）。パスワードはチャットに書かないよう添える
  - 他の自作アプリの鍵を使い回す: そのリポジトリの `keystore.properties` と `release-keystore.jks` をこのリポジトリ直下にコピーする
  - 新しく作る: Android Studio 同梱の keytool で作る
    ```sh
    "/c/Program Files/Android/Android Studio/jbr/bin/keytool" -genkeypair -v -keystore release-keystore.jks -alias release -keyalg RSA -keysize 2048 -validity 10000
    ```
    続けて `keystore.properties` に `storePassword=...` / `keyAlias=release` / `keyPassword=...` を書く
  - 鍵を作り直すと、端末に入っている release 版を上書き更新できなくなる（一度アンインストールが必要）ことも添える

### Step 4: コミット & push

`git status` で変更が AGENTS.md・README.md・docs/initial-design.md だけであること（鍵などの秘密情報が含まれないこと）を確認し、以下でコミットして push する。

```bash
git add AGENTS.md README.md docs/initial-design.md
git commit -m "Initialize <アプリ名> from android-app-template"
git push -u origin HEAD
```

### Step 5: 最初の Issue の起票

Skill ツールで `add-issue` を呼び、アプリの土台を作る Issue を起票する。渡す内容:

- **タイトル**: 「アプリを入れて開くと <アプリ名> の画面が表示される」
- **背景**: テンプレートから作ったばかりでアプリのコードがなく、機能を作る前にスマホに入れて開ける状態にする必要がある
- **ユーザー視点での変更内容**: スマホに <アプリ名> を入れられ、開くとアプリ名だけが書かれた画面が表示される。debug 版とリリース用の署名付き版を作れる
- **完了条件**: 対象端末に入れて開くと画面が表示される。GitHub リリース `v1` から APK を入手できる

add-issue の確認ステップ（背景の確認など）はそのまま従う。ここで渡す背景は確定済みなので改めて聞かなくてよい。

続けて、作りたい機能が決まっていれば、それも `add-issue` で起票するか聞く（任意）。

### Step 6: 完了報告

以下を報告する:

- 設定したアプリ名・パッケージ名・対象端末
- 起票した Issue の番号と URL
- 署名鍵の準備が必要かどうか
- 次にやること: `/run-issue` で最初の Issue から開発を始める

最後に必ず以下を **単独行** で表示する:

```
init-factory スキルを終了します
```
