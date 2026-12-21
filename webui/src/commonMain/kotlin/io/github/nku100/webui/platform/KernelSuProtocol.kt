package io.github.nku100.webui.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

fun parseKsuPackageNames(rawJson: String): List<String> {
    val array = try {
        Json.parseToJsonElement(rawJson) as? JsonArray
    } catch (error: Exception) {
        throw IllegalArgumentException("Invalid package name payload", error)
    } ?: throw IllegalArgumentException("Package name payload must be an array")

    return array.map { element ->
        val primitive = element as? JsonPrimitive
        if (primitive == null || !primitive.isString || primitive.content.isBlank()) {
            throw IllegalArgumentException("Package name entries must be non-empty strings")
        }
        primitive.content
    }.distinct()
}

fun normalizeKsuPackageMetadata(
    packageNames: List<String>,
    rawJson: String,
): List<PackageInfo> {
    val array = try {
        Json.parseToJsonElement(rawJson) as? JsonArray
    } catch (error: Exception) {
        throw IllegalArgumentException("Invalid package metadata payload", error)
    } ?: throw IllegalArgumentException("Package metadata payload must be an array")

    val metadataByPackage = mutableMapOf<String, MutableList<PackageMetadata>>()
    for (element in array) {
        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("Package metadata entries must be objects")
        if (obj.containsKey("error")) continue

        val packageName = obj.stringOrNull("packageName")?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Package metadata entry is missing packageName")
        metadataByPackage.getOrPut(packageName) { mutableListOf() } += PackageMetadata(
            packageName = packageName,
            label = obj.stringOrNull("appLabel")?.takeIf { it.isNotBlank() } ?: packageName,
            isSystem = obj.booleanOrNull("isSystem") ?: false,
            userId = obj.intOrNull("userId"),
            uid = obj.intOrNull("uid"),
        )
    }

    return packageNames.distinct().map { packageName ->
        val selected = metadataByPackage[packageName]
            ?.sortedWith(
                compareBy<PackageMetadata> { if (it.userId == 0) 0 else 1 }
                    .thenBy { it.userId ?: Int.MAX_VALUE }
                    .thenBy { it.uid ?: Int.MAX_VALUE }
            )
            ?.firstOrNull()
        PackageInfo(
            packageName = packageName,
            label = selected?.label ?: packageName,
            iconModel = "ksu://icon/$packageName",
            isSystemApp = selected?.isSystem ?: false,
        )
    }
}

private data class PackageMetadata(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val userId: Int?,
    val uid: Int?,
)

private fun JsonObject.primitiveOrNull(key: String): JsonPrimitive? =
    this[key] as? JsonPrimitive

private fun JsonObject.stringOrNull(key: String): String? =
    primitiveOrNull(key)?.takeIf { it.isString }?.content

private fun JsonObject.booleanOrNull(key: String): Boolean? =
    primitiveOrNull(key)?.takeUnless { it.isString }?.booleanOrNull

private fun JsonObject.intOrNull(key: String): Int? {
    val value = this[key] ?: return null
    if (value is JsonNull) return null
    val primitive = value as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.intOrNull
}
