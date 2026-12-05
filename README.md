# Darken

画面の明るさを最低にしてもまだ明るいときに、画面全体に暗いフィルターを重ねて、さらに暗くする Android アプリです。夜間や暗い場所での利用を想定しています。

アプリの画面でスイッチをオンにすると、画面上端の表示、通知バーの中、キーボードも含めて画面全体が暗くなり、オフにすると元に戻ります。暗さは画面の「明るさ」スライダーで調整できます（左ほど暗く、明るさ 10%〜90% を 5% 刻み。既定は 50%）。オフのときに動かしても暗くはならず、次にオンにしたときにその暗さになります。オン/オフと暗さは端末に保存され、アプリの終了・更新や端末の再起動のあとも前の状態に戻ります（ただし、再起動後の初回のロック解除前は暗くなりません）。使うには、端末の設定でユーザー補助の許可をオンにする必要があります（初めてオンにしたときに手順を案内します。画面の内容は読み取りません）。対応 OS は Android 16（API 36）以上です。

仕様と設計の詳細は [docs/initial-design.md](docs/initial-design.md) を参照してください。

## 開発の進め方

- `/add-issue <やりたいこと>` でタスクを GitHub Issue として起票する
- `/run-issue` で Issue を選び、内容に合ったサイクルで進める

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

release ビルドでは、APK を小さくするため R8 でコードとリソースを圧縮します。圧縮で debug ビルドと挙動が変わりうるため、端末での動作確認も release ビルドで行います（debug ビルドはコンパイルの確認・lint・単体テストに使います）。

release ビルドの署名には、リポジトリ直下の `keystore.properties` と keystore ファイル `release-keystore.jks` が必要です。どちらもコミットしません。動作確認も release ビルドで行うため、リリース時だけでなく動作確認の時点でこの 2 つが必要です。

`keystore.properties` には `storePassword` / `keyAlias` / `keyPassword` を書きます。`storeFile`（keystore のパス）は省略でき、省略すると `release-keystore.jks` が使われます。
