package tr.yasliasistan.core.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.consent.ConsentManager
import tr.yasliasistan.core.consent.ConsentPurpose
import tr.yasliasistan.core.consent.ConsentRecord
import tr.yasliasistan.core.consent.ConsentStatus
import tr.yasliasistan.core.consent.ConsentStore

/** UD-4 O-2..O-4: guide memory is stored only with the recipe consent, erased on withdrawal, expires after 180 days. */
class ConsentedMemoryTest {

    private class MapStore : KeyValueStore {
        val data = HashMap<String, Any>()
        override fun keys(): Set<String> = data.keys.toSet()
        override fun getString(key: String): String? = data[key] as? String
        override fun putString(key: String, value: String) { data[key] = value }
        override fun remove(keys: Collection<String>) { keys.forEach { data.remove(it) } }
    }

    private class ConsentMemoryStore : ConsentStore {
        val records = HashMap<ConsentPurpose, ConsentRecord>()
        override fun load(): List<ConsentRecord> = records.values.toList()
        override fun save(record: ConsentRecord) { records[record.purpose] = record }
        override fun clear() = records.clear()
    }

    private val day = 24L * 60 * 60 * 1000
    private var now = 1_000_000L
    private val store = MapStore()
    private val consents = ConsentManager(ConsentMemoryStore(), currentTextVersion = 1, clock = { now })
    private val memory = ConsentedMemory(store, { consents.status(ConsentPurpose.RECIPE_MEMORY) }, { now }).also { m ->
        consents.setListener { m.sweep() } // as AppConsents does in the app
    }

    @Test
    fun withdrawingTheRecipeConsentDeletesEveryStoredEntry() {
        consents.grant(ConsentPurpose.RECIPE_MEMORY)
        memory.put("route_text_size_1", "Ekran\u001FYazı boyutu")
        memory.put("launcher_map", "map")
        memory.put("folder_whatsapp", "place")
        memory.put("guide_level_photo", "2")
        store.data["guide_idle_ms"] = 20_000L // a setting, not personal
        assertEquals(5, store.data.size)

        consents.revoke(ConsentPurpose.RECIPE_MEMORY)

        assertEquals(setOf("guide_idle_ms"), store.keys())
        consents.grant(ConsentPurpose.RECIPE_MEMORY)
        assertNull("data does not come back when the consent is given again", memory.get("route_text_size_1"))
    }

    @Test
    fun withoutConsentNothingIsWrittenToTheStore() {
        memory.put("launcher_map", "map")
        memory.put("folder_whatsapp", "place")
        assertTrue(store.data.isEmpty())
        assertEquals("map", memory.get("launcher_map")) // kept only while the app runs
        consents.refuse(ConsentPurpose.RECIPE_MEMORY)
        memory.put("guide_level_photo", "1")
        assertTrue(store.data.isEmpty())
    }

    @Test
    fun sweepOnStartDeletesEntriesUnusedFor181DaysEvenIfNeverReadAgain() {
        consents.grant(ConsentPurpose.RECIPE_MEMORY)
        memory.put("route_old", "A")
        memory.put("launcher_map", "map")
        now += 100 * day
        memory.put("folder_new", "B")
        now += 81 * day // route_old and launcher_map: 181 days; folder_new: 81 days

        val restarted = ConsentedMemory(store, { consents.status(ConsentPurpose.RECIPE_MEMORY) }, { now })
        assertEquals(2, restarted.sweep())

        assertFalse(store.data.containsKey("route_old"))
        assertFalse(store.data.containsKey("launcher_map"))
        assertEquals("B", restarted.get("folder_new"))
    }

    @Test
    fun aRealUseRestartsThe180Days() {
        consents.grant(ConsentPurpose.RECIPE_MEMORY)
        memory.put("route_x", "A")
        now += 170 * day
        assertEquals("A", memory.get("route_x", touch = true))
        now += 170 * day
        memory.sweep()
        assertEquals("A", memory.get("route_x"))
        now += 181 * day
        assertNull(memory.get("route_x"))
        assertFalse(store.data.containsKey("route_x"))
    }

    @Test
    fun olderUnstampedEntriesAreRemovedAndSettingsKept() {
        consents.grant(ConsentPurpose.RECIPE_MEMORY)
        store.data["launcher_map"] = "legacy-without-time"
        store.data["guide_level_photo"] = 3 // an older int entry
        store.data["guide_idle_ms"] = 20_000L
        memory.sweep()
        assertEquals(setOf("guide_idle_ms"), store.keys())
    }

    @Test
    fun anOutdatedConsentKeepsEntriesUnusedUntilTheUserDecides() {
        consents.grant(ConsentPurpose.RECIPE_MEMORY)
        memory.put("route_x", "A")
        val newText = ConsentManager(ConsentMemoryStore().apply {
            save(ConsentRecord(ConsentPurpose.RECIPE_MEMORY, consents.record(ConsentPurpose.RECIPE_MEMORY)!!.decision, now, 1))
        }, currentTextVersion = 2, clock = { now })
        assertEquals(ConsentStatus.OUTDATED, newText.status(ConsentPurpose.RECIPE_MEMORY))
        val m = ConsentedMemory(store, { newText.status(ConsentPurpose.RECIPE_MEMORY) }, { now })
        m.sweep()
        assertNull("not used while outdated", m.get("route_x"))
        assertTrue(store.data.containsKey("route_x"))
        newText.refuse(ConsentPurpose.RECIPE_MEMORY)
        m.sweep()
        assertFalse(store.data.containsKey("route_x"))
    }
}
