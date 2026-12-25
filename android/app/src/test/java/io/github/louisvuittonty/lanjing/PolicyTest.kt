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
    @Test fun dockRequiresOnlyBottomInsetReservation() {
        assertTrue(listBottomInset(true))
        assertFalse(listBottomInset(false))
    }
}
