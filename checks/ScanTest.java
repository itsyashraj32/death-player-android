import dev.death.audio.ScanRules;

/** Standalone smoke test against the compiled Kotlin rules. No device audio needed. */
public class ScanTest {
    static int count;
    static void expect(boolean keep, String name, String path, String mime, boolean recording) {
        if (ScanRules.INSTANCE.accept(name,path,mime,recording)!=keep)
            throw new AssertionError(path+name);
        ++count;
    }
    public static void main(String[] args) {
        expect(false,"PTT-20250212-WA0001.opus","Music/","audio/ogg",false);
        expect(false,"x.ogg","Downloads/","audio/opus",false);
        expect(false,"voice.OPUS","Downloads/","audio/ogg",false);
        expect(false,"rec.m4a","Recordings/Call/","audio/mp4",false);
        expect(false,"file.mp3","Sounds/Call Recordings/","audio/mpeg",false);
        expect(false,"Call recording 2026.wav","Download/","audio/wav",false);
        expect(false,"call_20261220.wav","Download/","audio/wav",false);
        expect(false,"note.wav","Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/2021/","audio/wav",false);
        expect(false,"memo.mp3","Music/","audio/mpeg",true);
        expect(false,"abc.amr","Other/","audio/amr",false);
        expect(false,"abc.mp3","Notifications/","audio/mpeg",false);
        expect(true,"Afterimage.flac","Music/Band/","audio/flac",false);
        expect(true,"Call Me.mp3","Music/","audio/mpeg",false);
        expect(true,"Track.ogg","Download/","audio/ogg",false);
        expect(true,"Recording Studio.wav","Music/Live Recordings/","audio/wav",false);
        expect(true,"Short Intro.m4a","Music/","audio/mp4",false);
        System.out.println(count+" scan checks passed");
    }
}
