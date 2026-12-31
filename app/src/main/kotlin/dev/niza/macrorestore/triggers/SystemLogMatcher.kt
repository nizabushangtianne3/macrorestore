package dev.niza.macrorestore.triggers

/** 「系统日志条目」触发器的文字匹配（MacroDroid：包含/完全相同、正则、忽略大小写）。纯函数，便于测试。 */
object SystemLogMatcher {
    fun matches(text: String, pattern: String, mode: String, regex: Boolean, ignoreCase: Boolean): Boolean {
        if (pattern.isEmpty()) return true
        val flags = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
        return runCatching {
            when {
                regex -> Regex(pattern, flags).containsMatchIn(text)
                mode == "matches" -> if (ignoreCase) text.equals(pattern, ignoreCase = true) else text == pattern
                else -> if (ignoreCase) text.contains(pattern, ignoreCase = true) else text.contains(pattern)
            }
        }.getOrDefault(false)
    }
}
