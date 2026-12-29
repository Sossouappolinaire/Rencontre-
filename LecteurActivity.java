package bj.rencontre;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;

/** Lit une vidéo déjà enregistrée sur le téléphone de l'administrateur. */
public class LecteurActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.fenetre(this);
        LinearLayout l = U.col(this);
        l.addView(U.tv(this, String.valueOf(getIntent().getStringExtra("titre")), 18, true));
        VideoView vv = new VideoView(this);
        l.addView(vv, new LinearLayout.LayoutParams(-1, U.dp(this, 420)));
        U.add(l, U.retour(this));
        setContentView(l);
        MediaController mc = new MediaController(this);
        mc.setAnchorView(vv);
        vv.setMediaController(mc);
        vv.setOnErrorListener((m, w, e) -> {
            U.erreur(this, "Lecture impossible ici. La vidéo est bien enregistrée sur ton téléphone.");
            return true;
        });
        vv.setOnCompletionListener(m -> effacer());
        vv.setVideoURI(Uri.parse(getIntent().getStringExtra("uri")));
        vv.start();
    }

    boolean efface;

    /** Lecture terminée : la vidéo est supprimée du serveur. */
    void effacer() {
        String url = getIntent().getStringExtra("url"), id = getIntent().getStringExtra("id");
        if (url == null || efface) return;
        efface = true;
        Api.bg(() -> {
            try {
                org.json.JSONObject c = new org.json.JSONObject()
                        .put("p_identifiant", getIntent().getStringExtra("aid")).put("p_mdp", getIntent().getStringExtra("amdp"));
                String j = Api.call("POST", "/rest/v1/rpc/admin_ouvrir_session", c.toString(), null).trim();
                Api.jetonAdmin = j.equals("null") ? null : j.replace("\"", "");
                Api.call("DELETE", "/storage/v1/object/videos/" + url.substring(url.lastIndexOf('/') + 1), null, null);
                Api.call("POST", "/rest/v1/rpc/admin_video_recue", c.put("p_id", id).toString(), null);
                U.toast(this, "Vidéo effacée du serveur.");
            } catch (Exception e) {
                efface = false;
                U.erreur(this, "La vidéo n'a pas pu être effacée du serveur : " + U.msg(e, "réseau."));
            }
        });
    }
}
