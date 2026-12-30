package com.msmmovin.tubemate

import com.msmmovin.tubemate.config.AppConstants
import com.msmmovin.tubemate.data.model.PlatformType
import com.msmmovin.tubemate.util.UrlAndFileUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlAndFormatUnitTest {

    @Test
    fun brandingConstantsAreExact() {
        assertEquals("Msm TubeMate", AppConstants.APP_NAME)
        assertEquals("ORG: msm.movin 2022", AppConstants.ORG_COPYRIGHT)
    }

    @Test
    fun extractFirstUrlHandlesShareSheetText() {
        val shared = "Check this reel! https://www.instagram.com/reel/abc123/?igsh=xyz via @user"
        assertEquals(
            "https://www.instagram.com/reel/abc123/?igsh=xyz",
            UrlAndFileUtils.extractFirstUrl(shared)
        )
        assertNull(UrlAndFileUtils.extractFirstUrl("plain text without url"))
    }

    @Test
    fun platformDetectionWorksAcrossMajorSites() {
        assertEquals(PlatformType.YOUTUBE, PlatformType.detect("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(PlatformType.INSTAGRAM, PlatformType.detect("https://instagram.com/reel/xyz"))
        assertEquals(PlatformType.TWITTER, PlatformType.detect("https://x.com/user/status/123"))
        assertEquals(PlatformType.FACEBOOK, PlatformType.detect("https://fb.watch/abcd/"))
    }

    @Test
    fun formatHelpersProduceCleanStrings() {
        assertEquals("04:05", UrlAndFileUtils.formatDuration(245))
        assertEquals("1.5M views", UrlAndFileUtils.formatViews(1_500_000))
        assertEquals("Safe_Title_4K", UrlAndFileUtils.sanitizeFileName("Safe/Title:4K*"))
    }
}
