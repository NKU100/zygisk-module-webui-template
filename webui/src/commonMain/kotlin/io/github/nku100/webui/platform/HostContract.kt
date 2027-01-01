package io.github.nku100.webui.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

sealed interface HostSupport {
    data object Supported : HostSupport
    data object Unsupported : HostSupport
}

data class HostCapabilitySnapshot(
    val hasExec: Boolean,
    val hasToast: Boolean,
    val hasEnableEdgeToEdge: Boolean,
    val hasEnableInsets: Boolean,
    val pmVersion: Int,
    val ioVersion: Int,
)

fun evaluateHostSupport(snapshot: HostCapabilitySnapshot): HostSupport =
    if (snapshot.hasExec &&
        snapshot.hasToast &&
        (snapshot.hasEnableEdgeToEdge || snapshot.hasEnableInsets) &&
        snapshot.pmVersion >= 1 &&
        snapshot.ioVersion >= 1
    ) {
        HostSupport.Supported
    } else {
        HostSupport.Unsupported
    }

fun parseHostCapabilitySnapshot(rawJson: String): HostCapabilitySnapshot {
    val element = try {
        Json.parseToJsonElement(rawJson)
    } catch (error: Exception) {
        throw IllegalArgumentException("Invalid host capability payload", error)
    }
    val obj = element as? JsonObject
        ?: throw IllegalArgumentException("Host capability payload must be an object")

    fun booleanField(name: String): Boolean {
        val primitive = obj[name] as? JsonPrimitive
            ?: throw IllegalArgumentException("Missing capability field: $name")
        if (primitive.isString) {
            throw IllegalArgumentException("Capability field must be boolean: $name")
        }
        return primitive.booleanOrNull
            ?: throw IllegalArgumentException("Capability field must be boolean: $name")
    }

    fun intField(name: String): Int {
        val primitive = obj[name] as? JsonPrimitive
            ?: throw IllegalArgumentException("Missing capability field: $name")
        if (primitive.isString) {
            throw IllegalArgumentException("Capability field must be integer: $name")
        }
        return primitive.intOrNull
            ?: throw IllegalArgumentException("Capability field must be integer: $name")
    }

    return HostCapabilitySnapshot(
        hasExec = booleanField("hasExec"),
        hasToast = booleanField("hasToast"),
        hasEnableEdgeToEdge = booleanField("hasEnableEdgeToEdge"),
        hasEnableInsets = booleanField("hasEnableInsets"),
        pmVersion = intField("pmVersion"),
        ioVersion = intField("ioVersion"),
    )
}
