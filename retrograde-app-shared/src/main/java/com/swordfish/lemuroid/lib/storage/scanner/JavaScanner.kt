package com.swordfish.lemuroid.lib.storage.scanner

import com.swordfish.lemuroid.common.kotlin.toStringCRC32
import java.io.File
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.util.zip.CRC32

object JavaScanner {
    const val JAR_EXTENSION = "jar"
    const val JAD_EXTENSION = "jad"
    const val MAX_JAR_SIZE = 64L * 1024L * 1024L

    private const val MAX_ICON_BYTES = 256 * 1024
    private const val FORBIDDEN_URL_CHARS = "/\\:?#"

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val EMPTY_BRACKETS_REGEX = Regex("\\(\\s*\\)|\\[\\s*]")
    private val SUITE_SUFFIX_REGEX = Regex("\\s*midlet\\s+suite$", RegexOption.IGNORE_CASE)
    private val EDGE_CHARS = charArrayOf(' ', '-', ',', ';', ':')
    private val UNUSABLE_TITLE_REGEX =
        Regex(
            "(?:(?:my)?midlet|gamelet|game|main|test|app|untitled|mobileapplication|midlet-name)\\d*",
            RegexOption.IGNORE_CASE,
        )
    private val UNUSABLE_DEVELOPERS =
        setOf(
            "vendor",
            "midlet-vendor",
            "midlet vendor",
            "midlet suite vendor",
            "unknown",
            "none",
            "null",
            "n/a",
        )

    data class Info(val title: String?, val developer: String?)

    data class Midlet(val number: Int, val name: String)

    fun detect(channel: FileChannel): Info? {
        val jar = JarReader.open(channel) ?: return null
        val manifest = readManifest(jar) ?: return null
        if (!hasMainClass(jar, manifest)) return null
        return Info(
            title = cleanTitle(manifest[JavaManifest.KEY_NAME]),
            developer = cleanDeveloper(manifest[JavaManifest.KEY_VENDOR]),
        )
    }

    fun describeRejection(channel: FileChannel): String {
        val jar = JarReader.open(channel) ?: return "no readable ZIP directory"
        val manifest = readManifest(jar) ?: return "no readable manifest"
        val mainClass = manifest.mainClassEntry ?: return "no main class in MIDlet-1"
        return "main class $mainClass is missing"
    }

    fun readMidlets(channel: FileChannel): List<Midlet>? {
        val jar = JarReader.open(channel) ?: return null
        val manifest = readManifest(jar) ?: return null
        return manifest.midletNumbers.mapNotNull { number ->
            val classEntry = manifest.classEntryOf(number)?.takeIf { jar.hasEntry(it) } ?: return@mapNotNull null
            val className = classEntry.substringAfterLast('/').removeSuffix(".class")
            Midlet(number, manifest.nameOf(number)?.let { cleanText(it) }?.takeIf { it.isNotEmpty() } ?: className)
        }
    }

    fun readIcon(channel: FileChannel): ByteArray? {
        val jar = JarReader.open(channel) ?: return null
        val manifest = readManifest(jar) ?: return null
        val icon =
            manifest.iconEntries.firstNotNullOfOrNull { name ->
                jar.findEntry(name)?.takeIf { it.size <= MAX_ICON_BYTES }?.let { jar.read(it, MAX_ICON_BYTES) }
            }
        return icon ?: ByteArray(0)
    }

    fun readProgram(channel: FileChannel): String? {
        val jar = JarReader.open(channel) ?: return null
        val manifest = readManifest(jar) ?: return null
        if (!hasMainClass(jar, manifest)) return null
        val checksum = CRC32()
        jar.entries
            .filter { it.name.endsWith(".class") }
            .map { "${it.name} ${it.size} ${it.crc}\n" }
            .sorted()
            .forEach { checksum.update(it.toByteArray()) }
        return checksum.value.toStringCRC32()
    }

    internal fun isDescriptorOf(
        jadFile: File,
        jarFile: File,
        decodeUrl: (String) -> String?,
    ): Boolean {
        if (jadFile.parentFile != jarFile.parentFile) return false
        if (jadFile.length() !in 1L..JavaManifest.MAX_SIZE.toLong()) return false
        val bytes = jadFile.readBytes()
        if (bytes.contains(0)) return false
        val descriptor = JavaManifest.parse(bytes)
        val jarUrl = descriptor[JavaManifest.KEY_JAR_URL]?.removePrefix("./") ?: return false
        if (jarUrl.any { it in FORBIDDEN_URL_CHARS } || decodeUrl(jarUrl) != jarFile.name) return false
        val jarSize = descriptor[JavaManifest.KEY_JAR_SIZE]
        if (jarSize != null && jarSize.toLongOrNull() != jarFile.length()) return false
        if (descriptor[JavaManifest.KEY_FIRST_MIDLET] == null) return true
        return FileInputStream(jarFile).use { stream ->
            JarReader.open(stream.channel)?.let { hasMainClass(it, descriptor) } == true
        }
    }

    internal fun readManifest(jar: JarReader): JavaManifest? =
        jar.findEntry(JavaManifest.ENTRY_NAME)
            ?.takeIf { it.size in 1..JavaManifest.MAX_SIZE.toLong() }
            ?.let { jar.read(it, JavaManifest.MAX_SIZE) }
            ?.let { JavaManifest.parse(it) }

    internal fun hasMainClass(
        jar: JarReader,
        manifest: JavaManifest,
    ): Boolean = manifest.mainClassEntry?.let { jar.hasEntry(it) } == true

    internal fun cleanTitle(value: String?): String? =
        value
            ?.let { JavaScreenSize.removeSizes(it) }
            ?.replace('_', ' ')
            ?.replace(EMPTY_BRACKETS_REGEX, " ")
            ?.let { cleanText(it) }
            ?.replace(SUITE_SUFFIX_REGEX, "")
            ?.trim(*EDGE_CHARS)
            ?.takeIf { title -> title.any { it.isLetterOrDigit() } && !UNUSABLE_TITLE_REGEX.matches(title) }

    private fun cleanDeveloper(value: String?): String? =
        value
            ?.let { cleanText(it) }
            ?.takeIf { name -> name.any { it.isLetterOrDigit() } && name.lowercase() !in UNUSABLE_DEVELOPERS }

    private fun cleanText(value: String): String? =
        value
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .takeIf { text -> text.none { it == '\uFFFD' || it.isISOControl() } }
}
