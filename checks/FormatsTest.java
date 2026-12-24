import dev.death.audio.*;
import java.util.Set;
import java.nio.ByteBuffer;
import java.io.ByteArrayInputStream;

public class FormatsTest {
    static int n;
    static void test(boolean b) { if(!b) throw new AssertionError("Case "+(n+1)); ++n; }
    static FlacInfo read(int bits,int hz){
        var h=ByteBuffer.allocate(42).putInt(0x664c6143).putInt(0x80000022);
        h.putInt(18,(hz<<12)|(1<<9)|((bits-1)<<4));
        return FlacHeader.INSTANCE.read(new ByteArrayInputStream(h.array()));
    }
    public static void main(String[] args){
        var defaults=new Filters();
        var mp3=new Filters(Set.of("MP3"),true,true);
        var types=new Filters(Set.of("MP3","M4A"),false,false);
        var hires=new Filters(Set.of("Hi-Res FLAC"),true,true);
        var allFlac=new Filters(Set.of("FLAC"),true,true);
        test(defaults.matches("AAC",false));
        test(mp3.matches("MP3",false) && !mp3.matches("M4A",false));
        test(types.matches("M4A",false) && types.matches("MP3",false));
        test(!ScanRules.include("AUD-20261222-WA0023.mp3","Music/","",false,defaults));
        test(!ScanRules.include("a.m4a","WhatsApp Audio/","",false,defaults));
        test(ScanRules.include("a.m4a","WhatsApp Audio/","",false,types));
        test(ScanRules.include("a.m4a","Call Recordings/","",true,types));
        test(!read(16,44100).getHigh());
        test(!read(24,32000).getHigh());
        test(read(24,44100).getHigh());
        test(read(24,96000).getHz()==96000 && read(24,96000).getBits()==24);
        test(FlacHeader.INSTANCE.read(new ByteArrayInputStream(new byte[0]))==null);
        test(FlacHeader.INSTANCE.read(new ByteArrayInputStream(new byte[42]))==null);
        test(hires.matches("FLAC",true) && !hires.matches("FLAC",false));
        test(!hires.matches("WAV",true));
        test(allFlac.matches("FLAC",false) && allFlac.matches("FLAC",true));
        System.out.println(n+" format and filter checks passed");
    }
}
