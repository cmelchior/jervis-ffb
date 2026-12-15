package com.jervisffb.test

import com.jervisffb.engine.bb2020.BB7Rules2020
import com.jervisffb.engine.bb2020.StandardBB2020Rules
import com.jervisffb.engine.bb2020.inducements.wizards.WizardType2020
import com.jervisffb.engine.bb2025.BB7Rules2025
import com.jervisffb.engine.bb2025.StandardBB2025Rules
import com.jervisffb.engine.bb2025.inducements.wizards.WizardType2025
import com.jervisffb.engine.bb2025.skills.Bullseye
import com.jervisffb.engine.ext.d8
import com.jervisffb.engine.model.inducements.wizard.WizardType
import com.jervisffb.engine.rules.Rules
import com.jervisffb.engine.rules.common.procedures.D8DieRoll
import com.jervisffb.engine.rules.common.procedures.DieRoll
import com.jervisffb.engine.serialization.JervisSerialization.jervisEngineSerializerModule
import com.jervisffb.test.bb2025.createDefaultHomeTeamBB2025
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Smoke tests that exercise the polymorphic serializer registrations for
 * both rulesets. If a subclass registration goes missing after the split
 * of `generatedSerializer.kt` into three per-module files, these tests
 * will fail at serializing time with a `SerializationException`.
 */
class SerializerRoundTripTests {

    private val json = Json {
        useArrayPolymorphism = true
        allowStructuredMapKeys = true
        serializersModule = jervisEngineSerializerModule
    }

    @Test
    fun rerolledD8RoundTrip() {
        val thrower = createDefaultHomeTeamBB2025(StandardBB2025Rules()).first()
        val die = D8DieRoll.create(2.d8, indexInPool = 1).copyReroll(Bullseye(thrower), 7.d8)
        val serializer = PolymorphicSerializer(DieRoll::class)
        val serialized = json.encodeToJsonElement(serializer, die)
        assertEquals(die, json.decodeFromJsonElement(serializer, serialized))
    }

    @Test
    fun bb2020_wizardTypeEnumRoundTrip() {
        val original: WizardType = WizardType2020.HIRELING_SPORTS_WIZARD
        val serialized: JsonElement = json.encodeToJsonElement(PolymorphicSerializer(WizardType::class), original)
        val restored: WizardType = json.decodeFromJsonElement(PolymorphicSerializer(WizardType::class), serialized)
        assertEquals(original, restored)
    }

    @Test
    fun bb2025_wizardTypeEnumRoundTrip() {
        val original: WizardType = WizardType2025.SPORTS_WIZARD
        val serialized: JsonElement = json.encodeToJsonElement(PolymorphicSerializer(WizardType::class), original)
        val restored: WizardType = json.decodeFromJsonElement(PolymorphicSerializer(WizardType::class), serialized)
        assertEquals(original, restored)
    }

    @Test
    fun bb2020_rulesRoundTrip() {
        val original: Rules = StandardBB2020Rules()
        val serialized: JsonElement = json.encodeToJsonElement(PolymorphicSerializer(Rules::class), original)
        val restored: Rules = json.decodeFromJsonElement(PolymorphicSerializer(Rules::class), serialized)
        assertTrue(restored is StandardBB2020Rules, "Restored should be StandardBB2020Rules, was $restored")
        assertEquals(original.name, restored.name)
        assertEquals(original.baseVersion, restored.baseVersion)
    }

    @Test
    fun bb7_bb2020_rulesRoundTrip() {
        val original: Rules = BB7Rules2020()
        val serialized: JsonElement = json.encodeToJsonElement(PolymorphicSerializer(Rules::class), original)
        val restored: Rules = json.decodeFromJsonElement(PolymorphicSerializer(Rules::class), serialized)
        assertTrue(restored is BB7Rules2020, "Restored should be StandardBB2020Rules, was $restored")
        assertEquals(original.name, restored.name)
        assertEquals(original.baseVersion, restored.baseVersion)
    }

    @Test
    fun bb2025_rulesRoundTrip() {
        val original: Rules = StandardBB2025Rules()
        val serialized: JsonElement = json.encodeToJsonElement(PolymorphicSerializer(Rules::class), original)
        val restored: Rules = json.decodeFromJsonElement(PolymorphicSerializer(Rules::class), serialized)
        assertTrue(restored is StandardBB2025Rules, "Restored should be StandardBB2025Rules, was $restored")
        assertEquals(original.name, restored.name)
        assertEquals(original.baseVersion, restored.baseVersion)
    }

    @Test
    fun bb7_bb2025_rulesRoundTrip() {
        val original: Rules = BB7Rules2025()
        val serialized: JsonElement = json.encodeToJsonElement(PolymorphicSerializer(Rules::class), original)
        val restored: Rules = json.decodeFromJsonElement(PolymorphicSerializer(Rules::class), serialized)
        assertTrue(restored is BB7Rules2025, "Restored should be BB7Rules2025, was $restored")
        assertEquals(original.name, restored.name)
        assertEquals(original.baseVersion, restored.baseVersion)
    }
}
