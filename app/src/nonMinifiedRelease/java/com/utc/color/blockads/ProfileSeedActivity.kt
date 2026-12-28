package com.utc.color.blockads

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.utc.color.blockads.core.data.QueryDatabase
import com.utc.color.blockads.core.data.QueryEntity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Only present in the profile-generation variant, never debug or release APKs. */
@AndroidEntryPoint
class ProfileSeedActivity : ComponentActivity() {
    @Inject lateinit var database: QueryDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var status by mutableStateOf("PROFILE_PREPARING")
        setContent { BasicText(status, Modifier.safeDrawingPadding()) }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                database.queries().clearLogs()
                val now = System.currentTimeMillis()
                database.queries().insertBatch(
                    List(5000) {
                        QueryEntity(
                            timestamp = now - it,
                            domain = "ads$it.profile.test",
                            uid = android.os.Process.myUid(),
                            blocked = it % 2 == 0,
                            matchedRule = "||profile.test^",
                        )
                    },
                )
            }
            status = "PROFILE_READY"
        }
    }
}
