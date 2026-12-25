package io.github.louisvuittonty.lanjing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyTest {
    @Test fun publicPreviewStaysSharp() {
        assertFalse(shouldBlurThumbnail("sfw", false))
        assertFalse(shouldBlurThumbnail("sfw", true))
    }
    @Test fun restrictedPreviewIsBlurredByDefault() {
        assertTrue(shouldBlurThumbnail("sketchy", false))
        assertTrue(shouldBlurThumbnail("nsfw", false))
    }
    @Test fun explicitAdultRevealOnlyUnblursAdult() {
        assertFalse(shouldBlurThumbnail("nsfw", true))
        assertTrue(shouldBlurThumbnail("sketchy", true))
    }
    @Test fun restrictedPreviewBlurIsScaledToEightyPercent() {
        assertTrue(kotlin.math.abs(restrictedPreviewBlurDp() - 24f) < 0.001f)
        assertTrue(kotlin.math.abs(RestrictedPreviewVeilAlpha - 0.08f) < 0.001f)
    }
    @Test fun restrictedPreviewUsesCpuBlurOnlyOnAndroid26Through30() {
        assertTrue(needsCpuPreviewBlur(true, 26))
        assertTrue(needsCpuPreviewBlur(true, 30))
        assertFalse(needsCpuPreviewBlur(true, 25))
        assertFalse(needsCpuPreviewBlur(true, 31))
        assertFalse(needsCpuPreviewBlur(false, 29))
    }
}
