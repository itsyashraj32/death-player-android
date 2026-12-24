import static dev.death.audio.DriveStatusKt.*;

class DriveStatusTest {
    static int n;
    static void check(String value,String expected) {
        if (!value.contains(expected)) throw new AssertionError(value);
        n++;
    }
    public static void main(String[] args) {
        check(authMessage("UnknownHostException",null),"network");
        check(authMessage("SecurityException",null),"Android denied");
        check(authMessage("ApiException",10),"OAuth client");
        check(authMessage("OperationCanceledException",null),"cancelled");
        check(authMessage("AuthenticatorException",null),"authenticator");
        check(driveHttpMessage(403,"accessNotConfigured"),"Enable Google Drive API");
        check(driveHttpMessage(403,"insufficientPermissions"),"read access");
        check(driveHttpMessage(403,"userRateLimitExceeded"),"limit");
        check(driveHttpMessage(404,""),"folder link");
        check(driveHttpMessage(401,""),"renew");
        check(driveHttpMessage(500,""),"temporarily");
        long cap = 256L * 1048576;
        check(cacheLabel(0,cap),"0.0 / 256 MiB");
        check(cacheLabel(4096,cap),"<0.1");
        check(cacheLabel(2*1048576,cap),"2.0 / 256 MiB");
        check(cacheLabel(-2,cap),"UNAVAILABLE");
        check(cacheLabel(-1,cap),"CHECKING");
        System.out.println(n+" Drive status and cache label checks passed");
    }
}
