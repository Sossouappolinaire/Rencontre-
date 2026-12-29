package bj.rencontre;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import org.json.*;

public class MainActivity extends Activity {
    LinearLayout root;
    U.PBtn rafr;
    OtpView otp;
    boolean animation;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.fenetre(this);
        root = U.col(this);
        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }
    @Override protected void onResume() { super.onResume(); charger(); }

    void charger() {
        String id = U.id(this);
        if (id == null) {
            startActivity(new Intent(this, InscriptionActivity.class));
            finish();
            return;
        }
        if (LockActivity.pinDefini(this) && !LockActivity.deverrouille) {
            startActivity(new Intent(this, LockActivity.class));
            finish();
            return;
        }
        if (animation) return;
        if (getIntent().getBooleanExtra("auto", false)) {
            getIntent().removeExtra("auto");
            activationAutomatique();
            return;
        }
        Api.bg(() -> {
            try {
                JSONArray a = new JSONArray(Api.get("/rest/v1/membres?id=eq." + id
                        + "&select=statut,video_ok,prenom,pays,age,taille_cm,profession,description,sexe,cherche,type_relation,tous_pays"));
                if (a.length() == 0) { U.setId(this, null); runOnUiThread(this::charger); return; }
                JSONObject moi = a.getJSONObject(0);
                moi.put("photo_url", new JSONObject(Api.call("POST", "/rest/v1/rpc/photos",
                        new JSONObject().put("p_ids", new JSONArray().put(id)).toString(), null)).optString(id));
                runOnUiThread(() -> ecran(moi));
            } catch (Exception e) {
                U.erreur(this, "Erreur réseau : " + U.msg(e, "vérifie ta connexion puis réessaie."));
                runOnUiThread(() -> {
                    if (rafr != null) rafr.stop();
                    if (root.getChildCount() == 0) { // premier chargement échoué : ne pas laisser un écran vide
                        root.addView(U.header(this));
                        U.PBtn re = U.pulse(this, "Réessayer");
                        re.setOnClickListener(v -> { root.removeAllViews(); charger(); });
                        U.add(root, re);
                    }
                });
            }
        });
    }

    /** Juste après l'inscription : le code d'ouverture se saisit tout seul, puis le compte s'affiche. */
    void activationAutomatique() {
        animation = true;
        root.removeAllViews();
        root.addView(U.header(this));
        LinearLayout k = U.carte(this, root, "ACTIVATION");
        k.addView(U.tv(this, "Ouverture automatique de ton compte…", 14, false));
        OtpView auto = new OtpView(this, 6, null);
        auto.saisie.setEnabled(false);
        k.addView(auto, new LinearLayout.LayoutParams(-1, -2));
        String code = String.format(java.util.Locale.US, "%06d", new java.util.Random().nextInt(1000000));
        for (int i = 1; i <= 6; i++) {
            String debut = code.substring(0, i);
            auto.postDelayed(() -> auto.set(debut), 350L * i);
        }
        auto.postDelayed(() -> { animation = false; root.removeAllViews(); charger(); }, 2800);
    }

    void ecran(JSONObject m) {
        String s = m.optString("statut");
        boolean videoOk = m.optBoolean("video_ok");
        root.removeAllViews();
        if (s.equals("actif") || s.equals("attente_video") || s.equals("attente_validation")) {
            startActivity(new Intent(this, ListeActivity.class));
            finish();
            return;
        }
        root.addView(U.header(this));
        root.addView(U.tv(this, "Bienvenue " + m.optString("prenom") + " 💞", 22, true));
        rafr = U.connexion(this, "Actualiser");
        rafr.setOnClickListener(v -> { rafr.start("Actualisation"); charger(); });
        if (s.equals("demande_code") || s.equals("code_envoye")) {
            fiche(m);
            U.PBtn voir = U.btn(this, "👀 Voir les profils (sans photos)");
            voir.setOnClickListener(v -> startActivity(new Intent(this, ListeActivity.class).putExtra("limite", true)));
            U.add(root, voir);
            if (!videoOk && !s.equals("code_envoye")) {
                LinearLayout k = U.carte(this, root, "VIDÉO OBLIGATOIRE");
                k.addView(U.tv(this, "Pour être confirmé et voir les profils, envoie ta vidéo de 20 secondes filmée en direct.", 14, false));
                U.PBtn vb = U.inscription(this, "🎥 Enregistrer ma vidéo");
                vb.setOnClickListener(v -> startActivity(new Intent(this, VideoActivity.class)));
                U.add(k, vb);
            } else {
                LinearLayout k = U.carte(this, root, "CONFIRMATION");
                TextView d = U.tv(this, "✔ Vidéo envoyée.\nL'administrateur vérifie ton compte puis t'envoie un code de confirmation sur WhatsApp. Saisis-le ici.", 14, false);
                d.setGravity(android.view.Gravity.CENTER);
                d.setPadding(0, U.dp(this, 10), 0, U.dp(this, 14));
                k.addView(d);
                U.PBtn ok = U.valider(this, "Confirmer mon compte");
                otp = new OtpView(this, 6, () -> { if (!ok.busy) ok.performClick(); });
                k.addView(otp, new LinearLayout.LayoutParams(-1, -2));
                ok.setOnClickListener(v -> valider(otp.code().trim(), ok));
                Button coller = U.btn(this, "📋 Coller le code");
                coller.setTextSize(12);
                coller.setOnClickListener(v -> { if (!otp.coller(this, true)) U.erreur(this, "Aucun code à 6 chiffres copié. Copie le code depuis le message WhatsApp."); });
                U.add(k, coller);
                U.add(k, ok);
                otp.post(() -> otp.coller(this, false));
            }
            U.add(root, U.retour(this, "← Retour (changer de compte)", () -> {
                U.setId(this, null);
                startActivity(new Intent(this, InscriptionActivity.class));
                finish();
            }));
        } else {
            root.addView(U.tv(this, "\nTon compte a été refusé par l'administrateur.", 16, false));
        }
        U.add(root, rafr);
        LinearLayout bar = new LinearLayout(this);
        U.PBtn prm = U.btn(this, "⚙ Paramètres"), out = U.btn(this, "Déconnexion");
        prm.setOnClickListener(v -> startActivity(new Intent(this, ParametresActivity.class)));
        out.setOnClickListener(v -> U.deconnecter(this));
        bar.addView(prm, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(out, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Récapitulatif des renseignements donnés à l'inscription. */
    void fiche(JSONObject m) {
        LinearLayout k = U.carte(this, root, "MON COMPTE");
        android.graphics.Bitmap bm = U.b64(m.optString("photo_url"));
        if (bm != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            U.rond(iv);
            iv.setImageBitmap(bm);
            k.addView(iv, new LinearLayout.LayoutParams(U.dp(this, 110), U.dp(this, 110)));
        }
        String type = m.optString("type_relation");
        String texte = m.optString("prenom") + ", " + m.optInt("age") + " ans · " + m.optInt("taille_cm") + " cm"
                + "\n" + m.optString("profession") + " · " + m.optString("pays")
                + "\n" + (m.optString("sexe").equals("homme") ? "Homme" : "Femme")
                + " cherchant " + (m.optString("cherche").equals("homme") ? "un homme" : "une femme")
                + "\n" + (type.equals("deuxieme_epouse") ? "Deuxième épouse (polygamie)"
                : type.equals("sans_engagement") ? "Relation sans engagement" : "Relation sérieuse")
                + " · " + (m.optBoolean("tous_pays") ? "tous les pays" : "mon pays seulement")
                + "\n« " + m.optString("description") + " »";
        TextView t = U.tv(this, texte, 14, false);
        t.setGravity(android.view.Gravity.CENTER);
        t.setPadding(0, U.dp(this, 10), 0, 0);
        k.addView(t);
    }

    void valider(String code, U.PBtn ok) {
        if (code.length() != 6) { U.erreur(this, "Entre le code à 6 chiffres reçu sur WhatsApp."); return; }
        String id = U.id(this);
        ok.start("Vérification");
        Api.bg(() -> {
            try {
                JSONObject o = new JSONObject();
                o.put("p_id", id);
                o.put("p_code", code);
                String r = Api.call("POST", "/rest/v1/rpc/verifier_code_whatsapp", o.toString(), null);
                if (r.trim().equals("true")) runOnUiThread(() -> ok.succes(this::charger));
                else {
                    U.erreur(this, "Code incorrect, expiré ou bloqué après 5 essais. Demande un nouveau code à l'administrateur.");
                    runOnUiThread(() -> { ok.stop(); if (otp != null) otp.vider(); });
                }
            } catch (Exception e) { U.erreur(this, "Erreur : " + U.msg(e, "réseau.")); runOnUiThread(ok::stop); }
        });
    }
}
