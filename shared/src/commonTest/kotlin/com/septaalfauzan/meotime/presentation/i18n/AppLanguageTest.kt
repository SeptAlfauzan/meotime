package com.septaalfauzan.meotime.presentation.i18n

import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {

    @Test
    fun fromCode_mapsKnownValuesAndDefaultsToEnglish() {
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ID, AppLanguage.fromCode("id"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("fr"))
    }

    @Test
    fun stringsFor_returnsRepresentativeEnglishAndIndonesianCopy() {
        val en = stringsFor(AppLanguage.EN)
        val id = stringsFor(AppLanguage.ID)

        assertEquals("Settings", en.settingsTitle)
        assertEquals("Pengaturan", id.settingsTitle)
        assertEquals("Version 1.0.0", en.versionLabel)
        assertEquals("Versi 1.0.0", id.versionLabel)
    }
}
