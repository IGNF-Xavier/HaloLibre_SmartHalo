package org.halolibre.core

/** Langue de l'interface : le français sur un téléphone réglé en français, l'anglais sinon. */
object Lang {
    @Volatile
    var english = false
        private set

    /** [language] : code ISO de la langue du téléphone ou de l'application, par exemple « fr ». */
    fun use(language: String) { english = language != "fr" }

    val code get() = if (english) "en" else "fr"
}

/** Le texte dans la langue courante. Les deux versions restent côte à côte dans le code. */
fun tr(fr: String, en: String) = if (Lang.english) en else fr
