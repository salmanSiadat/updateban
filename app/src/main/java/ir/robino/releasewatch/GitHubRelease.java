package ir.robino.releasewatch;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import org.json.*;

final class GitHubRelease {
    final String tag;
    final boolean apk;
    final String assetData;
    final Instant published;
    final long id;

    private GitHubRelease(String tag, boolean apk, String assetData, Instant published, long id) {
        this.tag=tag; this.apk=apk; this.assetData=assetData; this.published=published; this.id=id;
    }

    private static GitHubRelease parse(JSONObject j) throws JSONException {
        String tag=j.getString("tag_name");
        if(tag.trim().isEmpty()||tag.length()>200) throw new JSONException("Invalid tag");
        Instant date=null;
        try { date=Instant.parse(j.optString("published_at","")); }
        catch(DateTimeParseException ignored){}
        JSONArray a=j.optJSONArray("assets");
        boolean apk=false;
        JSONArray data=new JSONArray();
        if(a!=null)for(int i=0;i<a.length();i++){
            JSONObject asset=a.optJSONObject(i);
            if(asset!=null && "uploaded".equals(asset.optString("state"))
                && asset.optString("name").toLowerCase(Locale.ROOT).endsWith(".apk")){
                apk=true;
                String name=asset.optString("name"), url=asset.optString("browser_download_url");
                if(name.length()<=250&&url.length()<=2048&&!ApkAssets.abi(name).isEmpty())
                    data.put(new JSONObject().put("name",name).put("browser_download_url",url).put("state","uploaded").put("size",asset.optLong("size",0)));
            }
        }
        return new GitHubRelease(tag,apk,data.toString(),date,j.optLong("id",0));
    }

    static GitHubRelease stable(String json) throws JSONException {
        JSONObject j=new JSONObject(json);
        if(j.optBoolean("draft")||j.optBoolean("prerelease"))throw new JSONException("Not stable");
        return parse(j);
    }

    // Only officially marked, published prereleases; newest publication in the API page.
    static GitHubRelease prerelease(String json) throws JSONException {
        JSONArray releases=new JSONArray(json);
        GitHubRelease best=null;
        for(int i=0;i<releases.length();i++){
            JSONObject j=releases.getJSONObject(i);
            if(j.optBoolean("draft")||!j.optBoolean("prerelease"))continue;
            GitHubRelease candidate=parse(j);
            if(candidate.published==null) continue;
            if(best==null||candidate.published.isAfter(best.published)
                ||(candidate.published.equals(best.published)&&candidate.id>best.id))best=candidate;
        }
        return best;
    }
}
