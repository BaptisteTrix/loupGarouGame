package com.nuitdeloups

import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    @Test fun readsVersionFromReleaseNotes() {
        assertEquals(12L, Update.parseVersion("""{"name":"Version 1.12","body":"APK. versionCode: 12"}"""))
        assertNull(Update.parseVersion("""{"body":"ancienne publication"}"""))
    }
}
