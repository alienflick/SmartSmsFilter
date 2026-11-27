package com.example.smartsmsfilter.sms

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract.BlockedNumbers as SysBlocked
import com.example.smartsmsfilter.filter.AddressNormalizer

object BlockedNumbers {
    fun list(context: Context): List<String> = try {
        val out = ArrayList<String>()
        context.contentResolver.query(
            SysBlocked.CONTENT_URI,
            arrayOf(SysBlocked.COLUMN_ORIGINAL_NUMBER),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { out.add(it) }
        }
        out
    } catch (e: SecurityException) {
        emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun normalizedSet(context: Context): Set<String> =
        list(context).map { AddressNormalizer.normalize(it) }.toSet()

    fun block(context: Context, address: String): Boolean = try {
        if (isBlocked(context, address)) {
            true
        } else {
            val values = ContentValues().apply {
                put(SysBlocked.COLUMN_ORIGINAL_NUMBER, address)
            }
            context.contentResolver.insert(SysBlocked.CONTENT_URI, values) != null
        }
    } catch (e: SecurityException) {
        false
    } catch (e: Exception) {
        false
    }

    fun unblock(context: Context, address: String): Boolean = try {
        // Remove all entries that normalize to the same address.
        val key = AddressNormalizer.normalize(address)
        var removed = false
        for (n in list(context)) {
            if (AddressNormalizer.normalize(n) == key) {
                android.provider.BlockedNumberContract.unblock(context, n)
                removed = true
            }
        }
        removed || android.provider.BlockedNumberContract.unblock(context, address) >= 0
    } catch (e: SecurityException) {
        false
    } catch (e: Exception) {
        false
    }

    fun isBlocked(context: Context, address: String): Boolean = try {
        val key = AddressNormalizer.normalize(address)
        android.provider.BlockedNumberContract.isBlocked(context, address) ||
            (key.isNotEmpty() && normalizedSet(context).contains(key))
    } catch (e: SecurityException) {
        false
    } catch (e: Exception) {
        false
    }
}
