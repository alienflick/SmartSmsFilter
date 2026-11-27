package com.example.smartsmsfilter.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.smartsmsfilter.filter.AddressNormalizer
import java.util.concurrent.ConcurrentHashMap

object ContactsRepository {
    private val nameCache = ConcurrentHashMap<String, String>()
    private const val NONE = "\u0000"

    @Volatile
    private var preloaded = false

    private fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun clearCache() {
        preloaded = false
        nameCache.clear()
    }

    @Synchronized
    fun preloadAll(context: Context) {
        if (preloaded || !hasPermission(context)) return
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                    val num = c.getString(1).orEmpty()
                    val key = AddressNormalizer.normalize(num)
                    if (key.isNotEmpty() && !nameCache.containsKey(key)) {
                        nameCache[key] = name
                    }
                }
            }
            preloaded = true
        }
    }

    fun lookupName(context: Context, address: String): String? {
        if (address.isBlank() || !hasPermission(context)) return null
        preloadAll(context)
        val key = AddressNormalizer.normalize(address)
        val cached = nameCache[key]
        if (cached != null) return if (cached == NONE) null else cached

        // Short codes or alphanumeric senders don't need slow PhoneLookup when bulk preload succeeded
        if (preloaded && (key.any { it.isLetter() } || key.length < 7)) {
            nameCache[key] = NONE
            return null
        }

        val name = runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)
            )
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        nameCache[key] = name ?: NONE
        return name
    }

    fun lookupContactUri(context: Context, address: String): Uri? {
        if (address.isBlank() || !hasPermission(context)) return null
        return runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1))
                } else null
            }
        }.getOrNull()
    }

    fun loadPhoneContacts(context: Context): List<Pair<String, String>> {
        if (!hasPermission(context)) return emptyList()
        return runCatching {
            val out = ArrayList<Pair<String, String>>()
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0).orEmpty()
                    val num = c.getString(1).orEmpty()
                    if (num.isNotBlank()) out.add(n to num)
                }
            }
            out
        }.getOrDefault(emptyList())
    }
}
