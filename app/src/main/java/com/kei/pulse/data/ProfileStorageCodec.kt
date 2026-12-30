package com.kei.pulse.data

import com.kei.pulse.model.PerformanceProfile
import com.kei.pulse.model.ProfileSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive

object ProfileStorageCodec {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    class Decoded(
        /** Every setup this build could read, by order. */
        val profiles: List<PerformanceProfile>,
        /** Entries it could NOT read, kept verbatim so a write never drops them. */
        val kept: List<JsonElement>,
        /** The raw text when it wasn't even a JSON array; null otherwise. */
        val unreadable: String?,
    )

    /**
     * Write [profiles], followed by the [kept] entries this build couldn't read — except any whose id is in
     * [replacedIds] or already in [profiles] (superseded, so it must not come back as a duplicate).
     */
    fun encodeProfiles(
        profiles: List<PerformanceProfile>,
        kept: List<JsonElement> = emptyList(),
        replacedIds: Set<String> = emptySet(),
    ): String {
        val superseded = replacedIds + profiles.map { it.id }
        val stored = profiles.map { profile ->
            json.encodeToJsonElement(
                StoredProfile(
                    id = profile.id,
                    name = profile.name,
                    source = profile.source.name,
                    order = profile.order,
                    isEditable = profile.isEditable,
                    isDeletable = profile.isDeletable,
                    maxFrequencies = profile.maxFrequencies.mapKeys { (policyId, _) -> policyId.toString() },
                ),
            )
        }
        return JsonArray(stored + kept.filterNot { idOf(it) in superseded }).toString()
    }

    fun parseProfiles(raw: String?): List<PerformanceProfile> = decodeProfiles(raw).profiles

    /** Decoded ONE ENTRY AT A TIME, as [PerAppConfigCodec] does: a setup this build can't read costs only itself. */
    fun decodeProfiles(raw: String?): Decoded {
        if (raw.isNullOrBlank()) return Decoded(emptyList(), emptyList(), null)
        val array = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            ?: return Decoded(emptyList(), emptyList(), unreadable = raw)
        val profiles = mutableListOf<PerformanceProfile>()
        val kept = mutableListOf<JsonElement>()
        array.forEach { element ->
            runCatching { json.decodeFromJsonElement<StoredProfile>(element).toProfile() }
                .onSuccess { profiles += it }
                .onFailure { kept += element }
        }
        return Decoded(profiles.sortedBy { it.order }, kept, null)
    }

    private fun idOf(element: JsonElement): String? =
        runCatching { (element as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun StoredProfile.toProfile() = PerformanceProfile(
        id = id,
        name = name,
        maxFrequencies = maxFrequencies.mapNotNull { (policyId, frequency) ->
            policyId.toIntOrNull()?.takeIf { frequency > 0 }?.let { it to frequency }
        }.toMap(),
        source = parseSource(source),
        order = order,
        isEditable = isEditable,
        isDeletable = isDeletable,
    )

    fun encodeIntMap(values: Map<Int, Int>): String {
        return json.encodeToString<Map<String, Int>>(
            values.toSortedMap().mapKeys { (policyId, _) -> policyId.toString() },
        )
    }

    fun parseIntMap(raw: String?): Map<Int, Int> {
        if (raw.isNullOrBlank()) return emptyMap()

        return runCatching {
            json.decodeFromString<Map<String, Int>>(raw).mapNotNull { (policyId, frequency) ->
                policyId.toIntOrNull()?.takeIf { frequency > 0 }?.let { it to frequency }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun encodeStringList(values: List<String>): String {
        return json.encodeToString<List<String>>(values)
    }

    fun parseStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun parseSource(raw: String): ProfileSource {
        return runCatching { ProfileSource.valueOf(raw) }.getOrDefault(ProfileSource.USER)
    }

    @Serializable
    private data class StoredProfile(
        val id: String,
        val name: String,
        val source: String = ProfileSource.USER.name,
        val order: Int = 0,
        val isEditable: Boolean = true,
        val isDeletable: Boolean = true,
        @SerialName("maxFrequencies")
        val maxFrequencies: Map<String, Int> = emptyMap(),
    )
}
