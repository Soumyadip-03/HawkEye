package com.soumyadip.haykeye.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.soumyadip.haykeye.data.AppDatabase
import com.soumyadip.haykeye.data.UrgentMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.soumyadip.haykeye.data.UrgentMessageDao
import com.soumyadip.haykeye.security.DatabaseLockedException
import com.soumyadip.haykeye.security.KeyPermanentlyLostException

class NotebookViewModel(application: Application) : AndroidViewModel(application) {

    private val _isDatabaseLocked = MutableStateFlow(false)
    val isDatabaseLocked: StateFlow<Boolean> = _isDatabaseLocked.asStateFlow()

    private val _isKeyPermanentlyLost = MutableStateFlow(false)
    val isKeyPermanentlyLost: StateFlow<Boolean> = _isKeyPermanentlyLost.asStateFlow()

    private val _messages = MutableStateFlow<List<UrgentMessage>>(emptyList())
    val messages: StateFlow<List<UrgentMessage>> = _messages.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    
    init {
        loadDatabase()
    }
    
    fun loadDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dao = AppDatabase.getDatabase(getApplication()).urgentMessageDao()
                _isDatabaseLocked.value = false
                _isKeyPermanentlyLost.value = false
                dao.getAllMessages().collect {
                    _messages.value = it
                }
            } catch (_: DatabaseLockedException) {
                _isDatabaseLocked.value = true
            } catch (_: KeyPermanentlyLostException) {
                _isKeyPermanentlyLost.value = true
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun retryLoadDatabase() {
        loadDatabase()
    }

    private suspend fun withDao(block: suspend (UrgentMessageDao) -> Unit) {
        try {
            val dao = AppDatabase.getDatabase(getApplication()).urgentMessageDao()
            block(dao)
        } catch (_: DatabaseLockedException) {
            _isDatabaseLocked.value = true
        } catch (_: KeyPermanentlyLostException) {
            _isKeyPermanentlyLost.value = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleReadStatus(message: UrgentMessage) {
        viewModelScope.launch(Dispatchers.IO) {
            withDao { it.markRead(message.id, !message.isRead) }
        }
    }

    fun deleteMessage(message: UrgentMessage) {
        viewModelScope.launch(Dispatchers.IO) {
            withDao { it.deleteById(message.id) }
        }
    }

    fun clearReadMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            withDao { it.deleteReadMessages() }
        }
    }

    fun deleteAllMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            withDao { it.deleteAll() }
        }
    }
}
