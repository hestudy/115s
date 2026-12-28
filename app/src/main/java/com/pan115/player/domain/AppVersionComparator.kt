package com.pan115.player.domain

/**
 * Semantic version comparator and SHA-256 checksum parser for GitHub Releases updates.
 */
object AppVersionComparator {

    private val SHA256_REGEX = Regex("""\b([a-fA-F0-9]{64})\b""")

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    /**
     * Returns true strictly when [remoteVersion] is newer than [currentVersion].
     * Supports SemVer with optional 'v' prefix and pre-release suffixes (e.g., 1.0.0 > 1.0.0-beta.1).
     */
    fun isRemoteNewer(currentVersion: String, remoteVersion: String): Boolean =
        compareVersions(remoteVersion, currentVersion) > 0

    fun compareVersions(a: String, b: String): Int {
        val parsedA = parse(a)
        val parsedB = parse(b)

        val maxCore = maxOf(parsedA.core.size, parsedB.core.size)
        for (i in 0 until maxCore) {
            val numA = parsedA.core.getOrElse(i) { 0 }
            val numB = parsedB.core.getOrElse(i) { 0 }
            if (numA != numB) return numA.compareTo(numB)
        }

        // Release version > pre-release version (e.g., 1.0.0 > 1.0.0-beta.1)
        val preA = parsedA.preRelease
        val preB = parsedB.preRelease
        if (preA.isEmpty() && preB.isEmpty()) return 0
        if (preA.isEmpty()) return 1
        if (preB.isEmpty()) return -1

        val maxPre = maxOf(preA.size, preB.size)
        for (i in 0 until maxPre) {
            val partA = preA.getOrNull(i) ?: return -1
            val partB = preB.getOrNull(i) ?: return 1
            val intA = partA.toIntOrNull()
            val intB = partB.toIntOrNull()
            val cmp = when {
                intA != null && intB != null -> intA.compareTo(intB)
                intA != null -> -1
                intB != null -> 1
                else -> partA.compareTo(partB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    /**
     * Extracts a lowercase 64-hex SHA-256 digest from either GitHub's "sha256:<hex>" field
     * or a standard sha256sum file ("<hex>  115s-v0.1.0-android.apk").
     */
    fun extractSha256(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().removePrefix("sha256:").removePrefix("SHA256:")
        return SHA256_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.lowercase()
    }

    private data class ParsedVersion(
        val core: List<Int>,
        val preRelease: List<String>
    )

    private fun parse(raw: String): ParsedVersion {
        val clean = normalizeVersion(raw).substringBefore('+')
        val dashIdx = clean.indexOf('-')
        val corePart = if (dashIdx >= 0) clean.substring(0, dashIdx) else clean
        val prePart = if (dashIdx >= 0) clean.substring(dashIdx + 1) else ""

        val coreNums = corePart.split('.')
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            .ifEmpty { listOf(0) }

        val preParts = if (prePart.isBlank()) emptyList() else prePart.split('.').filter { it.isNotBlank() }
        return ParsedVersion(core = coreNums, preRelease = preParts)
    }
}
