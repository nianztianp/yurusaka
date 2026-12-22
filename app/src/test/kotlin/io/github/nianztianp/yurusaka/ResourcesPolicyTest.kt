package io.github.nianztianp.yurusaka

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Design G2 / §7.3: the app is Japanese only. These checks read the resource files directly, so they also run in the
 * SDK-free `tools/jvm-check` build.
 */
class ResourcesPolicyTest {

    private val appDir: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(it, File(it, "app")) }
        .first { File(it, "src/main/res/values/strings.xml").exists() }
    private val res = File(appDir, "src/main/res")

    private fun parse(file: File): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    @Test
    fun onlyDefaultValuesExistSoThereIsNoEnglishOrOtherLanguageStrings() {
        val nonLanguage = setOf("night", "land", "port", "ldrtl", "ldltr", "notnight")
        val languageDirs = res.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values-") }
            .filter { dir -> dir.name.removePrefix("values-").split('-').any { it.matches(Regex("[a-z]{2,3}")) && it !in nonLanguage || it.startsWith("b+") || it.matches(Regex("r[A-Z]{2}")) } }
        assertTrue("language-specific resources: $languageDirs", languageDirs.isEmpty())
        assertTrue(File(res, "values/strings.xml").exists())
    }

    @Test
    fun localesConfigListsOnlyJapanese() {
        val locales = parse(File(res, "xml/locales_config.xml")).getElementsByTagName("locale")
        val names = (0 until locales.length).map { (locales.item(it) as Element).getAttribute("android:name") }
        assertEquals(listOf("ja"), names)
    }

    @Test
    fun manifestPointsAtTheLocalesConfig() {
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:localeConfig=\"@xml/locales_config\""))
    }

    @Test
    fun everyStringIsJapaneseOrAnAllowedSymbol() {
        val strings = parse(File(res, "values/strings.xml")).getElementsByTagName("string")
        val japanese = Regex("[\\u3040-\\u30FF\\u4E00-\\u9FFF]")
        // Units and the like that read the same in Japanese; everything else needs kana / kanji.
        val allowedTokens = setOf("OK", "m", "km", "ms", "cm")
        val placeholder = Regex("%\\d\\$[sd]")
        fun symbolic(text: String) = text.replace(placeholder, " ").split(Regex("\\s+")).filter { it.isNotEmpty() }
            .all { token -> token in allowedTokens || token.none { it.isLetter() } }
        val offenders = (0 until strings.length).map { strings.item(it) as Element }
            .filter { it.getAttribute("translatable") != "false" }
            .filterNot { japanese.containsMatchIn(it.textContent) || symbolic(it.textContent) }
            .map { it.getAttribute("name") + "=" + it.textContent }
        assertTrue("strings without Japanese text: $offenders", offenders.isEmpty())
    }
}
