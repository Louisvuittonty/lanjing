package io.github.louisvuittonty.lanjing

/** Restricted previews are image-derived but blurred until an explicit adult reveal. */
fun shouldBlurThumbnail(purity:String, reveal:Boolean):Boolean =
    purity.lowercase() != "sfw" && !(purity.equals("nsfw", ignoreCase=true) && reveal)

/** Content itself draws edge-to-edge; only chrome gets safe insets. */
fun listBottomInset(hasDock:Boolean):Boolean = hasDock
