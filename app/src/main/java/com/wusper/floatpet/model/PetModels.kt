package com.wusper.floatpet.model

import org.json.JSONObject
import java.util.UUID

enum class MediaType(val label: String) {
    IMAGE("圖片"),
    VIDEO("影片");

    companion object {
        fun fromName(name: String?): MediaType =
            entries.firstOrNull { it.name == name } ?: IMAGE
    }
}

enum class ResolutionPreset(val label: String, val maxDimension: Int) {
    ORIGINAL("原生", 0),
    P1080("1080p", 1080),
    P720("720p", 720);

    companion object {
        fun fromName(name: String?): ResolutionPreset =
            entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}

enum class MediaRecordSource(val label: String) {
    IMPORT("媒體"),
    CUTOUT("摳圖");

    companion object {
        fun fromName(name: String?): MediaRecordSource =
            entries.firstOrNull { it.name == name } ?: IMPORT
    }
}

data class MediaRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "媒體",
    val path: String,
    val mediaType: MediaType = MediaType.IMAGE,
    val source: MediaRecordSource = MediaRecordSource.IMPORT,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("path", path)
        put("mediaType", mediaType.name)
        put("source", source.name)
        put("createdAt", createdAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): MediaRecord = MediaRecord(
            id = obj.optString("id", UUID.randomUUID().toString()),
            title = obj.optString("title", "媒體"),
            path = obj.optString("path", ""),
            mediaType = MediaType.fromName(obj.optString("mediaType")),
            source = MediaRecordSource.fromName(obj.optString("source")),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
        )
    }
}

data class PetConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "桌寵",
    val enabled: Boolean = false,
    val mediaPath: String = "",
    val mediaType: MediaType = MediaType.IMAGE,
    val resolution: ResolutionPreset = ResolutionPreset.ORIGINAL,
    val videoLoop: Boolean = true,
    val loopGapMs: Int = 0, // 0 = 無縫循環, >0 = 明顯間隔毫秒
    val videoMuted: Boolean = true,
    val touchPassthrough: Boolean = false,
    val allowDirectTransform: Boolean = true,
    val opacity: Float = 1.0f,
    val xPx: Int = 120,
    val yPx: Int = 260,
    val widthDp: Int = 148,
    val heightDp: Int = 148,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("mediaPath", mediaPath)
        put("mediaType", mediaType.name)
        put("resolution", resolution.name)
        put("videoLoop", videoLoop)
        put("loopGapMs", loopGapMs)
        put("videoMuted", videoMuted)
        put("touchPassthrough", touchPassthrough)
        put("allowDirectTransform", allowDirectTransform)
        put("opacity", opacity.toDouble())
        put("xPx", xPx)
        put("yPx", yPx)
        put("widthDp", widthDp)
        put("heightDp", heightDp)
        put("createdAt", createdAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): PetConfig = PetConfig(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", "桌寵"),
            enabled = obj.optBoolean("enabled", false),
            mediaPath = obj.optString("mediaPath", ""),
            mediaType = MediaType.fromName(obj.optString("mediaType")),
            resolution = ResolutionPreset.fromName(obj.optString("resolution")),
            videoLoop = obj.optBoolean("videoLoop", true),
            loopGapMs = obj.optInt("loopGapMs", 0).coerceIn(0, 10000),
            videoMuted = obj.optBoolean("videoMuted", true),
            touchPassthrough = obj.optBoolean("touchPassthrough", false),
            allowDirectTransform = obj.optBoolean("allowDirectTransform", true),
            opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0.05f, 1.0f),
            xPx = obj.optInt("xPx", 120),
            yPx = obj.optInt("yPx", 260),
            widthDp = obj.optInt("widthDp", 148).coerceIn(48, 720),
            heightDp = obj.optInt("heightDp", 148).coerceIn(48, 720),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
        )
    }
}
