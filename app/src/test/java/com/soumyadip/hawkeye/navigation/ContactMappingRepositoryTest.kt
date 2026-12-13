package com.soumyadip.hawkeye.navigation

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ContactMappingRepositoryTest {

    private lateinit var repository: ContactMappingRepository
    private lateinit var fakePrefs: FakeSharedPreferences

    @Before
    fun setUp() {
        fakePrefs = FakeSharedPreferences()
        val fakeContext = FakeContext(fakePrefs)
        repository = ContactMappingRepository(fakeContext)
    }

    @Test
    fun testSaveAndGetPhoneNumberForSender() {
        repository.saveContactMapping("John Doe", "+919876543210")

        val phone1 = repository.getPhoneNumberForSender("John Doe")
        val phone2 = repository.getPhoneNumberForSender("john doe")
        val phone3 = repository.getPhoneNumberForSender("JOHN DOE")

        assertEquals("+919876543210", phone1)
        assertEquals("+919876543210", phone2)
        assertEquals("+919876543210", phone3)
    }

    @Test
    fun testSaveContactMappingTrimsWhitespace() {
        repository.saveContactMapping("  Jane Smith  ", "  +1234567890  ")

        val phone = repository.getPhoneNumberForSender("jane smith")
        assertEquals("+1234567890", phone)
    }

    @Test
    fun testSaveContactMappingBlankInputIgnored() {
        repository.saveContactMapping("", "+1234567890")
        repository.saveContactMapping("Alex", "")

        assertNull(repository.getPhoneNumberForSender(""))
        assertNull(repository.getPhoneNumberForSender("Alex"))
        assertTrue(repository.getAllMappings().isEmpty())
    }

    @Test
    fun testGetPhoneNumberForUnmappedSenderReturnsNull() {
        assertNull(repository.getPhoneNumberForSender("Unknown Sender"))
        assertNull(repository.getPhoneNumberForSender(""))
    }

    @Test
    fun testGetAllMappings() {
        repository.saveContactMapping("John", "+1111111111")
        repository.saveContactMapping("Mom", "+2222222222")

        val allMappings = repository.getAllMappings()
        assertEquals(2, allMappings.size)
        assertEquals("+1111111111", allMappings["john"])
        assertEquals("+2222222222", allMappings["mom"])
    }

    @Test
    fun testRemoveContactMapping() {
        repository.saveContactMapping("John", "+1111111111")
        repository.saveContactMapping("Mom", "+2222222222")

        repository.removeContactMapping("JOHN")

        assertNull(repository.getPhoneNumberForSender("John"))
        assertEquals("+2222222222", repository.getPhoneNumberForSender("Mom"))
        assertEquals(1, repository.getAllMappings().size)
    }

    @Test
    fun testClearAllMappings() {
        repository.saveContactMapping("John", "+1111111111")
        repository.saveContactMapping("Mom", "+2222222222")

        repository.clearAllMappings()

        assertTrue(repository.getAllMappings().isEmpty())
        assertNull(repository.getPhoneNumberForSender("John"))
        assertNull(repository.getPhoneNumberForSender("Mom"))
    }
}

private class FakeContext(private val fakePrefs: FakeSharedPreferences) : ContextWrapper(null) {
    override fun getApplicationContext(): Context = this
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = fakePrefs
}

private class FakeSharedPreferences : SharedPreferences {
    private val memoryStore = mutableMapOf<String, Any?>()
    private val listeners = mutableListOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    override fun getAll(): MutableMap<String, *> = HashMap(memoryStore)

    override fun getString(key: String, defValue: String?): String? {
        return (memoryStore[key] as? String) ?: defValue
    }

    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        return (memoryStore[key] as? MutableSet<String>) ?: defValues
    }

    override fun getInt(key: String, defValue: Int): Int = (memoryStore[key] as? Int) ?: defValue
    override fun getLong(key: String, defValue: Long): Long = (memoryStore[key] as? Long) ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = (memoryStore[key] as? Float) ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = (memoryStore[key] as? Boolean) ?: defValue
    override fun contains(key: String): Boolean = memoryStore.containsKey(key)

    override fun edit(): SharedPreferences.Editor = FakeEditor(memoryStore)

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        if (listener != null) listeners.add(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        listeners.remove(listener)
    }

    private class FakeEditor(private val store: MutableMap<String, Any?>) : SharedPreferences.Editor {
        private val tempChanges = mutableMapOf<String, Any?>()
        private val tempRemovals = mutableSetOf<String>()
        private var clearAll = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor {
            tempChanges[key] = value
            tempRemovals.remove(key)
            return this
        }

        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor {
            tempChanges[key] = values
            tempRemovals.remove(key)
            return this
        }

        override fun putInt(key: String, value: Int): SharedPreferences.Editor {
            tempChanges[key] = value
            tempRemovals.remove(key)
            return this
        }

        override fun putLong(key: String, value: Long): SharedPreferences.Editor {
            tempChanges[key] = value
            tempRemovals.remove(key)
            return this
        }

        override fun putFloat(key: String, value: Float): SharedPreferences.Editor {
            tempChanges[key] = value
            tempRemovals.remove(key)
            return this
        }

        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor {
            tempChanges[key] = value
            tempRemovals.remove(key)
            return this
        }

        override fun remove(key: String): SharedPreferences.Editor {
            tempRemovals.add(key)
            tempChanges.remove(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            tempChanges.clear()
            tempRemovals.clear()
            return this
        }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            if (clearAll) {
                store.clear()
            }
            for (key in tempRemovals) {
                store.remove(key)
            }
            for ((key, value) in tempChanges) {
                store[key] = value
            }
        }
    }
}
