package malteish.athlete.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import malteish.athlete.R
import malteish.athlete.health.Area
import malteish.athlete.training.TestKind
import malteish.athlete.ui.GlossaryMetric.*
import malteish.waistline.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Read both resource trees directly. Android's fallback to English must not hide missing translations. */
class GlossaryTest {
    private companion object {
        val fields = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        val en = translations("values")
        val de = translations("values-de")

        fun translations(directory: String): Map<Int, String> {
            val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            val strings = mutableMapOf<String, String>()
            for (file in File("src/main/res/$directory").listFiles().orEmpty().filter { it.extension == "xml" }) {
                val elements = builder.parse(file).getElementsByTagName("string")
                for (i in 0 until elements.length) {
                    val node = elements.item(i) as Element
                    strings[node.getAttribute("name")] = node.textContent
                }
            }
            return fields.filterValues { it in strings }.mapValues { strings.getValue(it.value) }
        }
    }

    @Test
    fun everySheetAndCaptionHasBothTranslations() {
        assertTrue(GLOSSARY_VERSION > 0)
        val all = GlossaryMetric.entries
        val ids = fields.filterValues { it.startsWith("gl_") || it.startsWith("glossary_") }.keys +
            all.flatMap { listOfNotNull(it.title, it.method, it.limits, it.uncertainty, it.topic.title) } + metricCaptions.keys
        for (strings in listOf(de, en)) {
            for (id in ids) assertTrue(fields[id], !strings[id].isNullOrBlank())
            assertEquals(all.size, all.map { strings.getValue(it.title) }.distinct().size)
            for ((id, metric) in metricCaptions) {
                val label = strings.getValue(id)
                assertEquals(label, metric, metricForCaption(label, strings::getValue))
            }
        }
    }

    @Test
    fun exactCaptionsOnlyAndNoGuessingFromUnits() {
        assertEquals(ACTIVE, metricForCaption("Bewegungszeit", de::getValue))
        assertEquals(RR, metricForCaption(en.getValue(R.string.raw_rr_values), en::getValue))
        assertEquals(ECG, metricForCaption("ECG", de::getValue))
        assertEquals(ACCELERATION, metricForCaption("ACC", en::getValue))
        for (label in listOf("", "2026-12-24", "5 kg", "84 bpm", "RR?", de.getValue(R.string.backup_folder))) {
            assertNull(metricForCaption(label, de::getValue))
        }
    }

    @Test
    fun bilingualIndexFindsTitlesAbbreviationsAndFormulasInEitherLanguage() {
        for (index in listOf(GlossaryIndex(de::getValue, en::getValue), GlossaryIndex(en::getValue, de::getValue))) {
            assertEquals(GlossaryMetric.entries.toSet(), index.search("  ").toSet())
            assertEquals(RMSSD, index.search(" rmssd ").first())
            assertEquals(ASCENT, index.search("Hoehengewinn").first())
            assertEquals(ASCENT, index.search("ELEVATION GAIN").first())
            assertEquals(ROCKPORT, index.search("VO2max").first())
            assertEquals(ROCKPORT, index.search("VO₂max").first())
            assertEquals(DFA, index.search("DFA-alpha1").first())
            assertEquals(DFA, index.search("DFA α1").first())
            assertEquals(RR, index.search("RR").first())
            assertEquals(PROTEINS, index.search("Eiweiss").first())
            assertEquals(TANAKA, index.search("HERITAGE Tanaka").single())
            assertTrue(index.search("HERITAGE", GlossaryTopic.STRENGTH).isEmpty())
            assertTrue(index.search("xqzxqz").isEmpty())
            assertEquals(GlossaryMetric.entries.filter { it.topic == GlossaryTopic.HRV }.toSet(),
                index.search("", GlossaryTopic.HRV).toSet())
        }
    }

    @Test
    fun fieldTestsAndHealthFieldsResolveWithoutAnyMeasurements() {
        assertEquals(TestKind.entries.size, TestKind.entries.map { GlossaryMetric.forTest(it) }.distinct().size)
        for (test in TestKind.entries) assertEquals(test.version, GlossaryMetric.forTest(test).methodVersion)
        assertEquals(WEIGHT, GlossaryMetric.forArea(Area.WEIGHT))
        assertEquals(BODY_FAT, GlossaryMetric.forArea(Area.FAT))
        assertEquals(FAT, GlossaryMetric.forArea(Area.NUTRITION, "fat"))
        assertEquals(TRIALS, GlossaryMetric.forArea(Area.CUSTOM, "fat"))
        assertEquals(NUTRIENT, GlossaryMetric.forArea(Area.NUTRITION, "custom"))
        for (key in Nutrients.gramsPerUnit.keys + listOf("salt", "alcohol", "fluoride", Nutrients.ENERGY, "burned-kilojoules")) {
            val metric = GlossaryMetric.forArea(Area.NUTRITION, key)
            assertEquals(key, metric.nutrient)
            if (key.endsWith("kilojoules")) continue
            for (strings in listOf(en, de)) assertTrue(key, strings.getValue(metric.method).contains("(" + Nutrients.unit(key) + ")"))
        }
    }

    @Test
    fun versionChangesRequireAReviewOfBothTranslations() {
        val revisions = listOf(GPS, ZONES, ARTIFACTS, RMSSD, RESTING_HR, BASELINE, TRIMP, RECOVERY, EFFICIENCY, SIMILAR_HR, DFA)
        assertEquals(listOf(2, 3, 4, 2, 3, 2, 1, 1, 1, 1, 1), revisions.map { it.methodVersion })
        for (strings in listOf(en, de)) {
            assertTrue(strings.getValue(ROCKPORT.limits).contains("343"))
            assertTrue(strings.getValue(TANAKA.limits).contains("514"))
            assertTrue(strings.getValue(DFA.method).contains("200"))
        }
    }
}
