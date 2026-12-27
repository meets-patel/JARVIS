package com.meetpatel.jarvis.core

import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactMatch(val name: String, val phoneNumber: String)

/**
 * Optional local contacts lookup (READ_CONTACTS).
 * Always handed to the confirmation dialog before opening the dialer — never places calls silently.
 */
object ContactsHelper {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun findByName(context: Context, nameQuery: String): ContactMatch? {
        if (!hasPermission(context) || nameQuery.isBlank()) return null
        val q = nameQuery.trim()
        return runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val proj = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val sel = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            context.contentResolver.query(uri, proj, sel, arrayOf("%$q%"), null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0).orEmpty()
                    val num = c.getString(1).orEmpty().replace(Regex("""[^\d+]"""), "")
                    if (num.length >= 3) ContactMatch(name, num) else null
                } else null
            }
        }.getOrNull()
    }
}
