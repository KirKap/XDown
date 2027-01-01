package com.xdown.app

import com.xdown.app.data.MediaStoreSaver
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaStoreSaverTest {
    @Test fun mediaFolderByFileKind() {
        assertEquals("Movies/XDown", MediaStoreSaver.collectionLabel(isVideo = true))
        assertEquals("Pictures/XDown", MediaStoreSaver.collectionLabel(isVideo = false))
    }
}
