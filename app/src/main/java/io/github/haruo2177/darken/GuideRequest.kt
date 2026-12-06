package io.github.haruo2177.darken

/**
 * 通知バーのボタン（#5）が許可がなくて切り替えられなかったときに、アプリの画面に出させる案内の向き。
 * 案内を出すだけで、オン/オフは変えない。
 */
enum class GuideRequest {
    /** オン用の案内（設定画面でオンにする手順）。 */
    TURN_ON,

    /** オフ用の案内（設定画面でオフにする手順）。 */
    TURN_OFF,
    ;

    companion object {
        /** 案内の向きを MainActivity へ渡す Intent の extra のキー。値は [name]。 */
        const val EXTRA = "io.github.haruo2177.darken.extra.GUIDE_REQUEST"

        /** extra の値から読む。ない・知らない値なら null（案内を出さない）。 */
        fun fromExtra(value: String?): GuideRequest? = entries.firstOrNull { it.name == value }
    }
}
