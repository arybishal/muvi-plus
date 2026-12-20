package com.muvi.player

private val URL_REGEX = Regex("""https?://[^\s<>"']+""")

/** First http(s) URL anywhere in shared text (caption-first shares included). */
fun extractFirstUrl(text: String): String? =
    URL_REGEX.find(text)?.value?.trimEnd('.', ',', ')', ']', '}', '!', '?')
