package io.github.haruo2177.darken.domain.model

/** オン/オフの切り替えを頼んだ結果。 */
enum class ToggleResult {
    /** 切り替えた（または、すでにその状態だった）。 */
    DONE,

    /** 準備の許可がないので切り替えられない。設定画面で操作してもらう。 */
    NEEDS_PERMISSION,
}
