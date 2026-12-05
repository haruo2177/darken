package io.github.haruo2177.darken.data.system

/**
 * ユーザー補助の有効一覧（Secure 設定 enabled_accessibility_services）の文字列を扱う。
 * 一覧は `pkg/cls` を `:` でつないだもの。cls は `.` で始まる短い形（pkg からの相対）のこともある。
 * 書き換えるのは対象の項目だけで、ほかのアプリの項目の並びと文字列はそのまま残す。
 * ComponentName は JVM のテストで使えないので、文字列だけで扱う。
 */
object EnabledServices {

    /** [list] に [target]（`pkg/cls` の完全な形）が含まれるか。空の項目は無視する。 */
    fun contains(list: String?, target: String): Boolean =
        entries(list).any { matches(it, target) }

    /** [list] の末尾に [target] を足す。すでにあればそのまま返す。 */
    fun add(list: String?, target: String): String {
        if (contains(list, target)) return list.orEmpty()
        val current = entries(list)
        return if (current.isEmpty()) target else (current + target).joinToString(SEPARATOR)
    }

    /** [list] から [target] の項目（短い形も含む）だけを除く。何も残らなければ空文字を返す。 */
    fun remove(list: String?, target: String): String =
        entries(list).filterNot { matches(it, target) }.joinToString(SEPARATOR)

    private fun entries(list: String?): List<String> {
        if (list == null || list == "null") return emptyList()
        return list.split(SEPARATOR).filter { it.isNotEmpty() }
    }

    private fun matches(entry: String, target: String): Boolean = expand(entry) == target

    /** `pkg/.Cls` を `pkg/pkg.Cls` に広げる。 */
    private fun expand(entry: String): String {
        val slash = entry.indexOf('/')
        if (slash < 0) return entry
        val pkg = entry.substring(0, slash)
        val cls = entry.substring(slash + 1)
        return if (cls.startsWith(".")) "$pkg/$pkg$cls" else entry
    }

    private const val SEPARATOR = ":"
}
