package com.example.gymlog.data.repository

import android.database.Cursor

internal fun Cursor.str(name: String): String {
    val i = getColumnIndexOrThrow(name)
    return if (isNull(i)) "" else getString(i)
}

internal fun Cursor.strOrNull(name: String): String? {
    val i = getColumnIndexOrThrow(name)
    return if (isNull(i)) null else getString(i)
}

internal fun Cursor.dbl(name: String): Double = getDouble(getColumnIndexOrThrow(name))

internal fun Cursor.dblOrNull(name: String): Double? {
    val i = getColumnIndexOrThrow(name)
    return if (isNull(i)) null else getDouble(i)
}

internal fun Cursor.lng(name: String): Long = getLong(getColumnIndexOrThrow(name))

internal fun Cursor.lngOrNull(name: String): Long? {
    val i = getColumnIndexOrThrow(name)
    return if (isNull(i)) null else getLong(i)
}

internal fun Cursor.int(name: String): Int = getInt(getColumnIndexOrThrow(name))

internal fun Cursor.intOrNull(name: String): Int? {
    val i = getColumnIndexOrThrow(name)
    return if (isNull(i)) null else getInt(i)
}
