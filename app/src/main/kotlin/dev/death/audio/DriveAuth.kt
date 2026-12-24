package dev.death.audio

import android.accounts.Account
import android.app.Activity
import android.content.Context
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.IOException
import java.util.concurrent.TimeUnit

object DriveAuth {
    fun statusCode(error:Throwable):Int? = (error as? com.google.android.gms.common.api.ApiException)?.statusCode
    fun afterConsent(ctx:Context,data:android.content.Intent?):String? =
        data?.let {Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(it).accessToken}
    fun token(ctx:Context,email:String,activity:Activity?):String {
        val req=AuthorizationRequest.builder()
            .setAccount(Account(email,"com.google"))
            .setRequestedScopes(listOf(Scope(Drive.scope))).build()
        val result=Tasks.await(Identity.getAuthorizationClient(ctx).authorize(req),30,TimeUnit.SECONDS)
        result.pendingIntent?.let{throw NeedsConsent(it.intentSender)}
        return result.accessToken ?: throw IOException("Drive consent required")
    }
    fun invalidate(ctx:Context,value:String) {
        val req=ClearTokenRequest.builder().setToken(value).build()
        Tasks.await(Identity.getAuthorizationClient(ctx).clearToken(req),10,TimeUnit.SECONDS)
    }
}
