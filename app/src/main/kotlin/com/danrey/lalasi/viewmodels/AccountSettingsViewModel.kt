// AccountSettingsViewModel.kt

package com.danrey.lalasi.viewmodels

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danrey.lalasi.App
import com.danrey.lalasi.constants.AccountChannelHandleKey
import com.danrey.lalasi.constants.AccountEmailKey
import com.danrey.lalasi.constants.AccountNameKey
import com.danrey.lalasi.constants.DataSyncIdKey
import com.danrey.lalasi.constants.InnerTubeCookieKey
import com.danrey.lalasi.constants.VisitorDataKey
import com.danrey.lalasi.ui.screens.profile.AccountKind
import com.danrey.lalasi.ui.screens.profile.AccountStore
import com.danrey.lalasi.ui.screens.profile.SwitchResult
import com.danrey.lalasi.utils.SyncUtils
import com.danrey.lalasi.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import androidx.datastore.preferences.core.edit

@HiltViewModel
class AccountSettingsViewModel @Inject constructor(
    private val syncUtils: SyncUtils,
) : ViewModel() {

    /**
     * The whole account switch, not just a new name: the account being left is saved together with its own data (library, playlists, history,
     * recap, queue), its session is signed out, the chat account is signed out, and the target's own profile, session and data are loaded:
     * brand new for an account that was never used, its own back for one that was. The app restarts to move the data, so for a change
     * of account this call does not return; coming back to Google restores its session and pulls its library again.
     */
    suspend fun switchAccount(context: Context, target: AccountKind): SwitchResult {
        val result = AccountStore.switchTo(context = context, target = target)
        if (result == SwitchResult.Switched && target == AccountKind.GOOGLE) syncUtils.performFullSync()
        return result
    }

    /** keeps the account as it is, signs it out and sends the app back to Welcome */
    suspend fun logoutToWelcome(context: Context) = AccountStore.logoutToWelcome(context)

    fun logoutAndClearSyncedContent(context: Context, onCookieChange: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {

            syncUtils.clearAllSyncedContent()

            App.forgetAccount(context)

            onCookieChange("")
        }
    }

    fun logoutKeepData(context: Context, onCookieChange: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            App.forgetAccount(context)
            withContext(Dispatchers.Main) {
                onCookieChange("")
            }
        }
    }

    fun saveTokenAndRestart(
        context: Context,
        cookie: String,
        visitorData: String,
        dataSyncId: String,
        accountName: String,
        accountEmail: String,
        accountChannelHandle: String,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.edit { settings ->
                settings[InnerTubeCookieKey] = cookie
                settings[VisitorDataKey] = visitorData
                settings[DataSyncIdKey] = dataSyncId
                settings[AccountNameKey] = accountName
                settings[AccountEmailKey] = accountEmail
                settings[AccountChannelHandleKey] = accountChannelHandle
            }
            withContext(Dispatchers.Main) {
                val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                context.startActivity(intent)
                Runtime.getRuntime().exit(0)
            }
        }
    }
}
