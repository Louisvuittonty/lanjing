package io.github.louisvuittonty.lanjing

/** The reveal switch applies only to known restricted ratings after access checks. */
fun shouldBlurThumbnail(purity: String, reveal: Boolean): Boolean = when (purity.lowercase()) {
    "sfw" -> false
    "sketchy", "nsfw" -> !reveal
    else -> true
}

/** b5 reduces only the restricted-preview blur strength, never card opacity. */
const val RestrictedPreviewBlurScale = 0.8f
const val RestrictedPreviewBaseBlurDp = 30f
const val RestrictedPreviewVeilAlpha = 0.08f
fun restrictedPreviewBlurDp():Float = RestrictedPreviewBaseBlurDp * RestrictedPreviewBlurScale

/** Compose blur is a no-op on Android 8–11. */
internal fun needsCpuPreviewBlur(restricted:Boolean, sdk:Int) = restricted && sdk in 26..30
