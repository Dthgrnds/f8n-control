package app.liuku

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import java.util.Locale

const val ENGLISH = "en"
/** Each language by its own name. English is used until another is chosen, whatever the phone's language is. */
val LANGUAGES = listOf(ENGLISH to "English", "sv" to "Svenska")

val Context.settings: SharedPreferences get() = getSharedPreferences("settings", Context.MODE_PRIVATE)

/** Changes nothing but the language. */
fun Context.chosenLanguage() = Configuration().apply { setLocale(Locale.forLanguageTag(settings.getString("language", null) ?: ENGLISH)) }
