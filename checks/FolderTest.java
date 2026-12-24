import dev.death.audio.FolderLink;
import dev.death.audio.FolderListing;
import static dev.death.audio.FolderLinkKt.sortedLibrary;
import java.util.*;

class FolderTest {
    static int n;
    static void check(boolean b){ if(!b)throw new AssertionError("case "+(n+1)); n++; }
    public static void main(String[] args) {
        String id="1234567890_A-B", url="https://drive.google.com/drive/folders/"+id;
        check(FolderLink.parse(id).getUrl().equals(url));
        check(FolderLink.parse(" "+url+"/?usp=sharing ").getUrl().equals(url));
        check(FolderLink.parse(url.replace("/drive/","/drive/u/1/")).getId().equals(id));
        check(FolderLink.parse(url+"?foo=bar&resourcekey=0-Ab_cd").getUrl().equals(url+"?resourcekey=0-Ab_cd"));
        for(String invalid:List.of("","http://drive.google.com/drive/folders/"+id,
            url.replace(".com",".com.invalid"),url.replace("drive.google.com","evil@drive.google.com"),
            url+"/other",url.replace("folders","file/d"),url+"?resourcekey=x%0a",url.replace(id,"123"))){
            check(FolderLink.parse(invalid)==null);
        }
        FolderListing<String> first=new FolderListing<>();
        check(first.values().isEmpty());
        check(first.visit("root") && !first.visit("root"));
        first.page("root","");first.page("root","page2");first.page("nested","");
        for(int i=1004;i>=0;i--)first.add("id"+i,String.format(Locale.ROOT,"Track %04d",i));
        first.add("id0","Track 0000");
        check(first.values().size()==1005);
        List<String> saved=sortedLibrary(first.values(),s->s,s->s);
        check(saved.get(0).equals("Track 0000") && saved.get(1004).equals("Track 1004"));
        check(sortedLibrary(List.of("z"," B","a","a"),s->s,s->s).equals(List.of("a"," B","z")));
        try { first.page("root","page2");throw new AssertionError("loop"); }
        catch(Exception ex){check(ex instanceof java.io.IOException);}
        FolderListing<String> next=new FolderListing<>();
        next.add("id0","Track 0000");next.add("new","New song");
        check(next.values().size()==2 && saved.size()==1005);
        System.out.println(n+" link, pagination and sorting checks passed");
    }
}
