package com.xdown.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonElement?.objOrNull(): JsonObject? = this as? JsonObject

internal fun JsonElement?.arrOrNull(): JsonArray? = this as? JsonArray

internal fun JsonObject.stringOrNull(key: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive ?: return null
    return primitive.content
}

internal fun JsonObject.longOrNull(key: String): Long? {
    val raw = stringOrNull(key) ?: return null
    return raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
}

internal fun JsonObject.intOrNull(key: String): Int? = longOrNull(key)?.toInt()

/** Убирает один уровень обёртки "result" у GraphQL-объекта, если он есть. */
internal fun JsonObject.unwrapResult(): JsonObject? = (this["result"] as? JsonObject) ?: this
