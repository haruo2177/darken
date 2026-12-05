# Darken 開発ガイド

## 基本方針

- `docs/initial-design.md`（存在する場合）を仕様とアーキテクチャの基準として確認する。
- 下の「技術スタック・アーキテクチャ」と既存コードの構成・命名規則に合わせる。
- 変更範囲を必要最小限にし、既存のユーザー変更を上書きしない。
- 実装後は変更内容に応じて Gradle のコンパイル、テスト、lint を実行する。
- 開発は GitHub Issue 単位で進める。タスクの起票は `/add-issue`、着手は `/run-issue`（内容に応じて dev-cycle / bug-cycle / spike-cycle / flex-cycle に振り分ける）。

## アプリ固有の設定

各スキル（dev-cycle など）はこの節を参照する。値を変えたらこの節を更新する。

| 項目 | 値 |
|---|---|
| アプリ名 | Darken |
| 概要 | 画面の明るさを最低にしてもまだ明るいときに、画面全体に暗いフィルターを重ねて、さらに暗くする（夜間・暗い場所用） |
| パッケージ名（applicationId / namespace） | `io.github.haruo2177.darken` |
| 対象端末 | motorola moto g66j 5G（Android 16 / API 36）のスマホ 1 台 |

## 技術スタック・アーキテクチャ

- 言語: Kotlin
- UI: Jetpack Compose（Material 3）
- アーキテクチャ: MVVM + Clean Architecture
  - `ui/`（画面・ViewModel）→ `domain/`（モデル・リポジトリのインターフェース）← `data/`（リポジトリの実装）
  - 状態は ViewModel が `StateFlow` で公開し、画面は `collectAsStateWithLifecycle` で購読する
  - `service/`（ユーザー補助サービス。`domain/` のリポジトリに依存し、リポジトリを購読して暗い膜を出し入れする）
- DI: Hilt（`di/` にモジュールを置く）
- 非同期: Kotlin Coroutines / Flow
- 永続化: 設定値は DataStore（Preferences。#4 で導入、`di/` で 1 つだけ作る）。構造化データが必要になったら Room
- テスト: JUnit による単体テスト（`app/src/test`）
- ビルド: Gradle Kotlin DSL + バージョンカタログ（`gradle/libs.versions.toml`）
- 配布: release 版は R8 でコードとリソースを圧縮する。debug 版と挙動が変わりうるので、動作確認は release 版を端末に入れて行う（debug 版はビルド・lint・単体テスト用）。keep ルールが必要になったら `app/proguard-rules.pro` を作り、`app/build.gradle.kts` の `proguardFiles` に追加する
- バージョン: `versionCode` / `versionName` は同じ整数（`1`, `2`, ...）。Git タグ・GitHub リリースは `v1`, `v2`, ...

## アプリ固有のレビュー観点

`/review` がこの節の項目を追加で確認する。機能が増えたら追記する。

- 状態の書き込みは、すべてリポジトリ経由で行っている（画面やサービスが、リポジトリを通さずに暗さの状態を変えていない）
- ユーザー補助サービスの宣言は最小にしている（画面の内容を取得しない、イベント種別を指定しない、`isAccessibilityTool` を付けない、アクセシビリティボタンのフラグを付けない）
- 外部から暗さを操作できる口（exported なレシーバーなど）を作っていない
- 暗さは domain の上下限（1 割〜9 割）の範囲内に収め、5% 刻みに丸めている（書き込み時と読み込み時の両方）

## 動作確認用の権限付与

dev-cycle がインストール後に実行する `adb` コマンド（危険な権限を宣言したら追記する）。`<シリアル>` は対象端末のシリアル。インストール後に実行するのは「付与」だけ。「取り消し」は、許可がないときの案内を確かめるときに使う。

付与（ユーザー補助の許可。ほかのアプリのユーザー補助サービスは残す）:

```bash
export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; export MSYS_NO_PATHCONV=1
SVC=io.github.haruo2177.darken/io.github.haruo2177.darken.service.DimAccessibilityService
CUR=$(adb -s <シリアル> shell settings get secure enabled_accessibility_services | tr -d '\r')
case ":$CUR:" in *":$SVC:"*) NEW="$CUR";; ":null:"|"::") NEW="$SVC";; *) NEW="$CUR:$SVC";; esac
adb -s <シリアル> shell settings put secure enabled_accessibility_services "$NEW" && adb -s <シリアル> shell settings put secure accessibility_enabled 1
```

取り消し（Darken の分だけ除く）:

```bash
export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; export MSYS_NO_PATHCONV=1
SVC=io.github.haruo2177.darken/io.github.haruo2177.darken.service.DimAccessibilityService
CUR=$(adb -s <シリアル> shell settings get secure enabled_accessibility_services | tr -d '\r')
NEW=$(printf '%s' "$CUR" | tr ':' '\n' | grep -vxF "$SVC" | paste -sd: -)
[ -n "$NEW" ] && [ "$NEW" != "$CUR" ] && adb -s <シリアル> shell settings put secure enabled_accessibility_services "$NEW"
```

- どちらも対象端末で効くことを確認済み。ただし、付与の「現在の値が空 / `null`」の分岐は実機では未検証。
- 取り消しは、Darken だけが有効な場合や Darken が含まれていない場合は何もせず、終了コード 1 で終わるが、失敗ではない。Darken だけが有効な場合は、端末の設定画面でオフにする。
- 取り消すとサービスが切断され、暗い膜は消える（保存したオン/オフは残るので、付与し直すと、保存がオンなら再び暗くなる）。
- 強制停止（`am force-stop`）すると、ユーザー補助の許可が外れる。上書きインストールでは外れない。

例（通知の権限）:

```bash
export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb -s <シリアル> shell pm grant <パッケージ名> android.permission.POST_NOTIFICATIONS
export PATH="$LOCALAPPDATA/Android/Sdk/platform-tools:$PATH"; adb -s <シリアル> shell pm revoke <パッケージ名> android.permission.POST_NOTIFICATIONS
```

## エージェント設定

- Claude Code 用スキルの正本は `.claude/skills` にある。Codex 用スキル `.agents/skills` の各 `SKILL.md` は、正本を参照する薄いアダプターである。スキルを追加・変更したら両方をそろえる。
- Claude Code / Codex 共通の dev-cycle フック本体は `.agents/hooks/dev-cycle-next.sh` にあり、各クライアントの設定（`.claude/settings.json` / `.codex/hooks.json`）から呼び出す。
- コミット・push は `git-diff-processor` スキル（ユーザーの `~/.claude/skills` にある）を使う。
- `.claude/settings.local.json` は端末固有・ユーザー固有のため、リポジトリにコミットしない。
- リポジトリ内に MCP サーバー定義は置かない。MCP が必要な場合は、認証情報を含めず、利用者のホスト設定で構成する。
