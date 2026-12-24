package dev.death.audio

fun cacheLabel(bytes:Long,limit:Long):String = when {
    bytes == -1L -> "CHECKING…"
    bytes < 0 -> "CACHE UNAVAILABLE"
    else -> {
        val used = if(bytes in 1..52428) "<0.1" else String.format(java.util.Locale.US,"%.1f",bytes/1048576.0)
        "$used / ${limit/1048576L} MiB"
    }
}

fun authMessage(kind:String,code:Int?):String = when {
    kind=="OperationCanceledException" || code==16 -> "Google authorization was cancelled or timed out. Choose the account again."
    kind=="TimeoutException" || kind=="SocketTimeoutException" || code==15 -> "Google sign-in timed out. Retry with a connection."
    kind=="UnknownHostException" || kind=="ConnectException" || code==7 -> "Google sign-in needs a network connection."
    code==10 -> "Google rejected this app configuration (10). Check the Android OAuth client and signing certificate."
    kind=="SecurityException" -> "Android denied access to this account. Choose it again in the same phone profile."
    kind=="AuthenticatorException" -> "Google authenticator declined access. Verify the Android OAuth client, signing SHA-1 and test account. Retry with Connect or Sync."
    kind=="IOException" -> "Google did not return access. Check the connection and account permissions."
    else -> "Google authorization failed" + (code?.let{" ($it)"} ?: "") + ". Retry with the registered test account."
}

fun driveHttpMessage(code:Int,reason:String):String {
    val detail=when {
        code==401 -> "Sign in again to renew access."
        code==429 || reason in setOf("rateLimitExceeded","userRateLimitExceeded","dailyLimitExceeded") ->
            "Drive request limit reached. Retry later."
        code==403 && reason=="accessNotConfigured" -> "Enable Google Drive API in the app’s Cloud project."
        code==403 && reason=="insufficientPermissions" -> "Approve read access to Drive, then retry."
        code==403 -> "Drive denied access. Check folder permissions and the selected account."
        code==404 -> "Check the folder link and whether this account can open it."
        code in 500..599 -> "Drive is temporarily unavailable. Retry later."
        else -> "Could not read this folder. Check the link and retry."
    }
    return "Drive $code · $detail"
}
