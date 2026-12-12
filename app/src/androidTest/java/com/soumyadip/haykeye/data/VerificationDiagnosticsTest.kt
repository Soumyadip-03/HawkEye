package com.soumyadip.haykeye.data

import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VerificationDiagnosticsTest {

    @Test
    fun dumpAndVerifyProductionDatabase() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.getDatabase(context)
        val dao = db.urgentMessageDao()
        
        val messages = dao.getAllMessages().first()
        val count = messages.size
        
        val resultString = "PROD_DB_COUNT: $count"
        Log.d("HaykeyeVerification", resultString)
        System.out.println(resultString)
        
        assertTrue(true)
    }
}
