package com.example.domain

enum class ApkBuildVariant(val key: String, val label: String) {
    RELEASE("release", "Release"),
    DEBUG("debug", "Debug"),
    UNKNOWN("unknown", "Standar")
}

data class ReleaseApkAsset(
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val variant: ApkBuildVariant = AppUpdateEngine.inferApkVariant(fileName)
)

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val publishedAt: String = "",
    val isPreRelease: Boolean = false,
    val apkSizeBytes: Long? = null,
    val apkSha256: String? = null,
    val checksumAssetUrl: String? = null,
    val apkAssets: List<ReleaseApkAsset> = emptyList(),
    val selectedApkVariant: ApkBuildVariant = ApkBuildVariant.UNKNOWN
) {
    val preferredDownloadUrl: String
        get() = apkDownloadUrl?.takeIf { it.isNotBlank() } ?: htmlUrl

    fun findAlternateApkAsset(currentFileName: String?): ReleaseApkAsset? {
        val cleanCurrent = currentFileName?.trim().orEmpty()
        return apkAssets.firstOrNull { asset ->
            cleanCurrent.isEmpty() || !asset.fileName.equals(cleanCurrent, ignoreCase = true)
        }
    }

    fun withSelectedApkAsset(asset: ReleaseApkAsset): GitHubReleaseInfo {
        return copy(
            apkDownloadUrl = asset.downloadUrl,
            apkFileName = asset.fileName,
            apkSizeBytes = asset.sizeBytes,
            apkSha256 = asset.sha256,
            selectedApkVariant = asset.variant
        )
    }
}

/**
 * Logika murni untuk normalisasi repositori GitHub, parsing JSON GitHub Releases API,
 * seleksi varian APK yang kompatibel dengan tanda tangan terpasang, dan perbandingan versi SemVer
 * tanpa ketergantungan framework Android atau org.json.
 */
object AppUpdateEngine {

    const val DEFAULT_REPO_SLUG = "adrnhvis/duitku"
    const val DEFAULT_RELEASES_PAGE_URL = "https://github.com/adrnhvis/duitku/releases"

    private val SLUG_SEGMENT_REGEX = Regex("^[A-Za-z0-9_.-]+$")

    fun inferApkVariant(fileName: String?): ApkBuildVariant {
        val lower = fileName.orEmpty().trim().lowercase()
        if (lower.isEmpty()) return ApkBuildVariant.UNKNOWN
        return when {
            lower.contains("-debug") ||
                lower.contains("_debug") ||
                lower.contains(".debug.") ||
                lower.endsWith("debug.apk") -> ApkBuildVariant.DEBUG
            lower.contains("-release") ||
                lower.contains("_release") ||
                lower.contains(".release.") ||
                lower.endsWith("release.apk") -> ApkBuildVariant.RELEASE
            else -> ApkBuildVariant.UNKNOWN
        }
    }

    fun selectBestApkAsset(
        assets: List<ReleaseApkAsset>,
        preferDebugVariant: Boolean
    ): ReleaseApkAsset? {
        if (assets.isEmpty()) return null
        return if (preferDebugVariant) {
            assets.firstOrNull { it.variant == ApkBuildVariant.DEBUG }
                ?: assets.firstOrNull { it.variant == ApkBuildVariant.UNKNOWN }
                ?: assets.first()
        } else {
            assets.firstOrNull { it.variant == ApkBuildVariant.RELEASE }
                ?: assets.firstOrNull { it.variant == ApkBuildVariant.UNKNOWN }
                ?: assets.first()
        }
    }

    /**
     * Mengubah input berupa `owner/repo` atau URL GitHub penuh menjadi slug `owner/repo` yang bersih.
     * Mengembalikan null jika format tidak valid.
     */
    fun normalizeRepoSlug(rawInput: String): String? {
        var cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return null

        cleaned = cleaned
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")

        if (cleaned.startsWith("github.com/", ignoreCase = true)) {
            cleaned = cleaned.substring("github.com/".length)
        } else if (cleaned.equals("github.com", ignoreCase = true)) {
            return null
        } else if ("://" in cleaned || "." in cleaned.substringBefore("/")) {
            return null
        }

        val segments = cleaned
            .trim('/')
            .split('/')
            .filter { it.isNotBlank() }

        if (segments.size < 2) return null

        val owner = segments[0]
        val repo = segments[1].removeSuffix(".git")

        if (owner == "." || owner == ".." || repo == "." || repo == "..") return null
        if (!SLUG_SEGMENT_REGEX.matches(owner) || !SLUG_SEGMENT_REGEX.matches(repo)) return null

        return "$owner/$repo"
    }

    /**
     * Mem-parse JSON respons endpoint `/repos/{owner}/{repo}/releases/latest`.
     */
    fun parseGitHubReleaseJson(
        jsonString: String,
        preferDebugVariant: Boolean = false
    ): GitHubReleaseInfo? {
        if (jsonString.isBlank()) return null
        return runCatching {
            val root = SimpleJsonParser(jsonString).parseValue() as? Map<*, *> ?: return null
            parseReleaseMap(root, preferDebugVariant)
        }.getOrNull()
    }

    /**
     * Mem-parse JSON array respons endpoint `/repos/{owner}/{repo}/releases`,
     * mengambil rilis non-draft terbaru (termasuk pre-release jika belum ada rilis stabil).
     */
    fun parseGitHubReleaseListJson(
        jsonString: String,
        preferDebugVariant: Boolean = false
    ): GitHubReleaseInfo? {
        if (jsonString.isBlank()) return null
        return runCatching {
            val entries = SimpleJsonParser(jsonString).parseValue() as? List<*> ?: return null
            for (item in entries) {
                val map = item as? Map<*, *> ?: continue
                val parsed = parseReleaseMap(map, preferDebugVariant)
                if (parsed != null) return@runCatching parsed
            }
            null
        }.getOrNull()
    }

    private fun parseReleaseMap(
        root: Map<*, *>,
        preferDebugVariant: Boolean
    ): GitHubReleaseInfo? {
        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        val htmlUrl = (root["html_url"] as? String)?.trim().orEmpty()
        if (tagName.isEmpty() || htmlUrl.isEmpty()) return null

        val isDraft = root["draft"] as? Boolean ?: false
        if (isDraft) return null

        val isPreRelease = root["prerelease"] as? Boolean ?: false
        val rawName = (root["name"] as? String)?.trim().orEmpty()
        val title = rawName.ifEmpty { tagName }
        val body = (root["body"] as? String)?.trim().orEmpty()
        val publishedAt = (root["published_at"] as? String)?.trim().orEmpty()

        val apkAssets = mutableListOf<ReleaseApkAsset>()
        var checksumAssetUrl: String? = null
        val assets = root["assets"] as? List<*>
        if (assets != null) {
            for (entry in assets) {
                val asset = entry as? Map<*, *> ?: continue
                val name = (asset["name"] as? String)?.trim().orEmpty()
                val downloadUrl = (asset["browser_download_url"] as? String)?.trim().orEmpty()
                if (!downloadUrl.startsWith("https://", ignoreCase = true)) continue

                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkAssets.add(
                        ReleaseApkAsset(
                            fileName = name,
                            downloadUrl = downloadUrl,
                            sizeBytes = (asset["size"] as? Number)?.toLong()?.takeIf { it > 0L },
                            sha256 = normalizeSha256Hex(asset["digest"] as? String),
                            variant = inferApkVariant(name)
                        )
                    )
                } else if (checksumAssetUrl == null && isSha256ChecksumFileName(name)) {
                    checksumAssetUrl = downloadUrl
                }
            }
        }

        val selectedApk = selectBestApkAsset(apkAssets, preferDebugVariant)

        return GitHubReleaseInfo(
            tagName = tagName,
            versionName = stripVersionPrefix(tagName),
            title = title,
            changelog = body,
            htmlUrl = htmlUrl,
            apkDownloadUrl = selectedApk?.downloadUrl,
            apkFileName = selectedApk?.fileName,
            publishedAt = publishedAt,
            isPreRelease = isPreRelease,
            apkSizeBytes = selectedApk?.sizeBytes,
            apkSha256 = selectedApk?.sha256,
            checksumAssetUrl = checksumAssetUrl,
            apkAssets = apkAssets,
            selectedApkVariant = selectedApk?.variant ?: ApkBuildVariant.UNKNOWN
        )
    }

    private fun isSha256ChecksumFileName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower == "sha256sums.txt" ||
            lower == "sha256sums" ||
            (lower.contains("sha256") && lower.endsWith(".txt"))
    }

    private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")

    /**
     * Menormalkan nilai hash SHA-256 (misal `sha256:ABCD...` atau hex 64 karakter)
     * menjadi huruf kecil 64 karakter. Mengembalikan null jika format tidak valid.
     */
    fun normalizeSha256Hex(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .removePrefix("sha256:")
            .removePrefix("SHA256:")
            .trim()
            .lowercase()
        return cleaned.takeIf { SHA256_HEX_REGEX.matches(it) }
    }

    /**
     * Mem-parse isi file `SHA256SUMS.txt` keluaran `sha256sum` dan mengambil hash SHA-256
     * untuk nama berkas target (atau baris `.apk` tunggal / satu-satunya entri valid jika target null).
     */
    fun parseSha256SumsText(content: String, targetFileName: String? = null): String? {
        if (content.isBlank()) return null
        val target = targetFileName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        var apkFallbackHash: String? = null
        var apkLineCount = 0
        var firstValidHash: String? = null
        var validLineCount = 0

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue

            val parts = line.split(Regex("\\s+"), limit = 2)
            val hash = normalizeSha256Hex(parts.getOrNull(0)) ?: continue
            val rawName = parts.getOrNull(1)
                ?.trim()
                ?.removePrefix("*")
                ?.substringAfterLast('/')
                ?.substringAfterLast('\\')
                ?.lowercase()
                .orEmpty()

            validLineCount++
            if (firstValidHash == null) firstValidHash = hash
            if (rawName.endsWith(".apk")) {
                apkLineCount++
                if (apkFallbackHash == null) {
                    apkFallbackHash = hash
                }
            }
            if (target != null && rawName == target) {
                return hash
            }
        }

        return when {
            target == null && apkFallbackHash != null -> apkFallbackHash
            target == null && validLineCount == 1 -> firstValidHash
            target != null && apkLineCount == 1 -> apkFallbackHash
            else -> null
        }
    }

    fun formatShortSha256(sha256Hex: String?): String {
        val clean = normalizeSha256Hex(sha256Hex) ?: return ""
        return "${clean.take(8)}…${clean.takeLast(6)}"
    }

    fun formatBytesReadable(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        if (kb < 1024.0) {
            return "${kb.toInt().coerceAtLeast(1)} KB"
        }
        val mbTimesTen = ((bytes / (1024.0 * 1024.0)) * 10.0).toInt()
        val whole = mbTimesTen / 10
        val tenth = mbTimesTen % 10
        return "$whole.$tenth MB"
    }

    /**
     * Menghapus awalan `v`/`V` dan spasi dari tag versi.
     */
    fun stripVersionPrefix(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V").trim()
    }

    private data class ParsedSemVer(
        val numbers: List<Int>,
        val prerelease: String
    )

    private fun parseSemVer(raw: String): ParsedSemVer? {
        val withoutPrefix = stripVersionPrefix(raw)
        if (withoutPrefix.isEmpty()) return null
        val withoutBuild = withoutPrefix.substringBefore('+')
        val corePart = withoutBuild.substringBefore('-').trim()
        val prePart = if ('-' in withoutBuild) {
            withoutBuild.substringAfter('-').trim()
        } else {
            ""
        }
        val rawSegments = corePart.split('.')
        if (rawSegments.isEmpty()) return null
        val nums = rawSegments.map { seg ->
            seg.toIntOrNull() ?: return null
        }
        return ParsedSemVer(numbers = nums, prerelease = prePart)
    }

    /**
     * Mengembalikan true jika `latestTag` secara semantik lebih baru daripada `currentVersion`.
     */
    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latest = parseSemVer(latestTag)
        val current = parseSemVer(currentVersion)

        if (latest == null || current == null) {
            val cleanLatest = stripVersionPrefix(latestTag)
            val cleanCurrent = stripVersionPrefix(currentVersion)
            return cleanLatest.isNotEmpty() && cleanLatest != cleanCurrent
        }

        val maxLen = maxOf(latest.numbers.size, current.numbers.size)
        for (i in 0 until maxLen) {
            val l = latest.numbers.getOrElse(i) { 0 }
            val c = current.numbers.getOrElse(i) { 0 }
            if (l != c) return l > c
        }

        if (latest.prerelease.isEmpty() && current.prerelease.isEmpty()) return false
        if (latest.prerelease.isEmpty()) return true
        if (current.prerelease.isEmpty()) return false
        return latest.prerelease > current.prerelease
    }

    fun cleanChangelogSnippet(rawBody: String, maxChars: Int = 500): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return "Tidak ada catatan perubahan tambahan pada rilis ini."
        val normalized = trimmed
            .replace("\r\n", "\n")
            .replace(Regex("\n{3,}"), "\n\n")
        return if (normalized.length <= maxChars) {
            normalized
        } else {
            normalized.take(maxChars).trimEnd() + "..."
        }
    }

    private class SimpleJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) error("Unexpected EOF")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                if (src[pos] != '"') error("Expected string key at $pos")
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') error("Expected ':' at $pos")
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == '}') {
                    pos++
                    return map
                }
                error("Expected ',' or '}' at $pos")
            }
            error("Unterminated object")
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < src.length && src[pos] == ']') {
                    pos++
                    return list
                }
                error("Expected ',' or ']' at $pos")
            }
            error("Unterminated array")
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    if (pos >= src.length) error("Unterminated escape")
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                error("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "0123456789+-.eE") {
                pos++
            }
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDouble()
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
