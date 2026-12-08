package com.jcmr5720.mel.media

data class GalleryFile(
    val name: String, val size: Long, val mime: String,
    val dateMillis: Long? = null, val durationMillis: Long? = null
) {
    val effectiveDateMillis: Long? get() = dateMillis ?: name.substringAfter('_', "").substringBefore('.')
        .toLongOrNull()?.takeIf { it in 946684800000L..4102444800000L }
}
