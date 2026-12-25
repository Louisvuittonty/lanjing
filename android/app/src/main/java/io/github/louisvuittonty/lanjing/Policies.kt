package io.github.louisvuittonty.lanjing

/** Restricted previews are image-derived but blurred until an explicit adult reveal. */
fun shouldBlurThumbnail(purity:String, reveal:Boolean):Boolean =
    purity.lowercase() != "sfw" && !(purity.equals("nsfw", ignoreCase=true) && reveal)

/** b5 reduces only the restricted-preview blur strength, never card opacity. */
const val RestrictedPreviewBlurScale = 0.8f
const val RestrictedPreviewBaseBlurDp = 30f
const val RestrictedPreviewVeilAlpha = 0.08f
fun restrictedPreviewBlurDp():Float = RestrictedPreviewBaseBlurDp * RestrictedPreviewBlurScale

/** Content itself draws edge-to-edge; only chrome gets safe insets. */
fun listBottomInset(hasDock:Boolean):Boolean = hasDock
