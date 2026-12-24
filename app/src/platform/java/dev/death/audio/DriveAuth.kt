package dev.death.audio

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import java.io.IOException
import java.util.concurrent.TimeUnit

// Offline-built preview. Delegate authorization to the system Google authenticator.
object DriveAuth {
    fun statusCode(error:Throwable):Int? = null
    // AccountManager resolves consent within getAuthToken.
    fun afterConsent(ctx:Context,data:android.content.Intent?):String? = null
    fun token(ctx:Context,email:String,activity:Activity?):String {
        val manager=AccountManager.get(ctx)
        val account=Account(email,"com.google")
        val type="oauth2:"+Drive.scope
        val future=if(activity!=null) manager.getAuthToken(account,type,null,activity,null,null)
            else manager.getAuthToken(account,type,null,false,null,null)
        val result=future.getResult(if(activity==null)20L else 150L,TimeUnit.SECONDS)
        return result.getString(AccountManager.KEY_AUTHTOKEN)?.takeIf { it.isNotBlank() }
            ?: throw IOException("Drive consent required")
    }
    fun invalidate(ctx:Context,value:String) {
        AccountManager.get(ctx).invalidateAuthToken("com.google",value)
    }
}
