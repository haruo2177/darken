package io.github.haruo2177.darken.data.system

import kotlinx.coroutines.flow.Flow

/**
 * ユーザー補助の有効一覧（Secure 設定 enabled_accessibility_services）を読み書きする口。
 * 書くのはこの一覧だけで、accessibility_enabled は書かない（OS が一覧に合わせて自分で更新する。#10 で実機確認）。
 */
interface AccessibilitySettings {

    /** Darken のサービス名（`pkg/cls` の完全な形）。 */
    val darkenServiceId: String

    fun readEnabledServices(): String?

    /** 書けたら true。権限がない（SecurityException）なら false。 */
    fun writeEnabledServices(value: String): Boolean

    /** 一覧を書く権限（WRITE_SECURE_SETTINGS。パソコンから与える準備の許可）があるか。 */
    fun canWriteSecureSettings(): Boolean

    /** 一覧が変わったという合図。値は運ばないので、受けたら読み直す。 */
    val enabledServicesChanges: Flow<Unit>
}
