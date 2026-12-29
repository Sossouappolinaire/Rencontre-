package bj.rencontre;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import org.json.*;

public class ListeActivity extends Activity {
    LinearLayout list;
    TextView couples;
    String me;
    JSONObject moi;
    boolean disc = false, limite = false;

    TextView salut, section;
    EditText recherche;
    LinearLayout ongletMembres, ongletDiscussions;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.fenetre(this);
        me = U.id(this);
        limite = getIntent().getBooleanExtra("limite", false);
        LinearLayout ecran = new LinearLayout(this);
        ecran.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r = U.col(this);

        LinearLayout tete = U.bandeau(this, "Bonjour 👋", "Des rencontres vraies, près de chez toi");
        salut = (TextView) tete.getChildAt(0);
        couples = U.tv(this, "💑", 14, true);
        couples.setTextColor(0xFFFFFFFF);
        couples.setPadding(0, U.dp(this, 10), 0, U.dp(this, 8));
        couples.setOnClickListener(v -> voirCouples());
        tete.addView(couples);
        tete.addView(U.tuiles(this, new String[]{"👥", "💬", "🎥", "🔒"},
                new String[]{"Membres", "Discussions", "Ma vidéo", "Sécurité"},
                new Runnable[]{() -> ouvrirOnglet(false), () -> ouvrirOnglet(true),
                        () -> startActivity(new Intent(this, VideoActivity.class)),
                        () -> startActivity(new Intent(this, LockActivity.class).putExtra("mode", "creer"))}));
        r.addView(tete);

        recherche = U.et(this, "🔍 Rechercher un membre…");
        recherche.setSingleLine(true);
        recherche.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int n, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int n, int c) { filtrer(); }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
        U.add(r, recherche);

        section = U.tv(this, "", 17, true);
        r.addView(section);

        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(U.dp(this, 3), U.dp(this, 3), U.dp(this, 3), U.dp(this, 3));
        sv.addView(list);
        r.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        ecran.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(0xFFFFFFFF);
        nav.setElevation(U.dp(this, 10));
        ongletMembres = U.onglet(this, "🏠", "Membres", () -> ouvrirOnglet(false));
        ongletDiscussions = U.onglet(this, "💬", "Discussions", () -> ouvrirOnglet(true));
        for (LinearLayout o : new LinearLayout[]{ongletMembres, ongletDiscussions,
                U.onglet(this, "⚙", "Paramètres", () -> startActivity(new Intent(this, ParametresActivity.class))),
                U.onglet(this, "🚪", "Quitter", () -> U.deconnecter(this))})
            nav.addView(o, new LinearLayout.LayoutParams(0, -2, 1));
        ecran.addView(nav);
        setContentView(ecran);
    }

    void ouvrirOnglet(boolean discussions) {
        if (limite && discussions) { bloque(); return; }
        disc = discussions; charger();
    }
    void bloque() { U.dialogue(this, "Compte non confirmé", "Confirme ton compte pour voir les photos, cliquer et discuter."); }

    /** Photos fournies par le serveur aux seuls comptes confirmés. */
    JSONObject photos(java.util.List<String> ids) throws Exception {
        return new JSONObject(Api.call("POST", "/rest/v1/rpc/photos",
                new JSONObject().put("p_ids", new JSONArray(ids)).toString(), null));
    }

    void voirCouples() {
        if (limite) { bloque(); return; }
        Api.bg(() -> {
            try {
                JSONArray a = new JSONArray(Api.call("POST", "/rest/v1/rpc/liste_couples", "{}", null));
                String r = Api.call("POST", "/rest/v1/rpc/mon_couple", "{}", null).trim();
                JSONObject mien = r.isEmpty() || r.equals("null") ? null : new JSONObject(r);
                StringBuilder s = new StringBuilder();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    s.append("💑 ").append(o.optString("a")).append(" et ").append(o.optString("b"))
                     .append(" sont en couple (").append(o.optString("pays")).append(")\n");
                }
                if (mien != null) s.append("\nWhatsApp de ").append(mien.optString("prenom")).append(" : ").append(mien.optString("whatsapp"));
                runOnUiThread(() -> U.dialogue(this, "Couples", s.length() == 0 ? "Aucun couple pour le moment." : s.toString()));
            } catch (Exception e) { U.toast(this, "Erreur réseau."); }
        });
    }

    /** Masque les cartes qui ne correspondent pas à la recherche. */
    void filtrer() {
        String q = recherche.getText().toString().trim().toLowerCase();
        for (int i = 0; i < list.getChildCount(); i++) {
            android.view.View v = list.getChildAt(i);
            Object t = v.getTag();
            v.setVisibility(t == null || t.toString().contains(q) ? android.view.View.VISIBLE : android.view.View.GONE);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        moi = null; // recharge le profil (la vidéo a pu être ajoutée)
        Presence.start(me);
        charger();
        if (!LockActivity.pinDefini(this) && !getSharedPreferences("lock", 0).getBoolean("refuse", false)) {
            getSharedPreferences("lock", 0).edit().putBoolean("refuse", true).apply();
            startActivity(new Intent(this, LockActivity.class).putExtra("mode", "creer"));
        }
    }
    @Override protected void onPause() { super.onPause(); Presence.leave(); }

    void charger() {
        list.removeAllViews();
        section.setText(disc ? "Discussions récentes" : "Profils pour toi");
        ongletMembres.setAlpha(disc ? 0.45f : 1f);
        ongletDiscussions.setAlpha(disc ? 1f : 0.45f);
        Api.bg(() -> {
            try {
                if (moi == null) {
                    JSONArray profil = new JSONArray(Api.get("/rest/v1/membres?id=eq." + me + "&select=prenom,pays,pays_code,sexe,cherche,video_ok,type_relation,tous_pays"));
                    if (profil.length() == 0) { // compte supprimé : retour à l'aiguillage
                        runOnUiThread(() -> { startActivity(new Intent(this, MainActivity.class)); finish(); });
                        return;
                    }
                    moi = profil.getJSONObject(0);
                }
                int n = new JSONArray(Api.get("/rest/v1/couples_public?select=id")).length();
                String t = "💑 " + n + " couple(s) formé(s)   " + U.drapeau(moi.getString("pays_code")) + " " + moi.getString("pays");
                String bonjour = "Bonjour, " + moi.optString("prenom") + " 👋";
                runOnUiThread(() -> { couples.setText(t); salut.setText(bonjour); });
                if (disc) discussions(); else membres();
            } catch (Exception e) { U.toast(this, "Erreur réseau."); }
        });
    }

    void membres() throws Exception {
        if (!limite && !moi.optBoolean("video_ok")) {
            runOnUiThread(() -> {
                list.removeAllViews();
                list.addView(U.tv(this, "\n🎥 Pour voir les membres, enregistre d'abord ta vidéo de 20 secondes (filmée en direct).", 16, false));
                U.PBtn vb = U.inscription(this, "Enregistrer ma vidéo");
                vb.setOnClickListener(v -> startActivity(new Intent(this, VideoActivity.class)));
                U.add(list, vb);
            });
            return;
        }
        boolean partout = moi.optBoolean("tous_pays");
        String monPays = moi.getString("pays_code"), type = moi.optString("type_relation", "serieuse");
        java.util.HashSet<String> enLigne = new java.util.HashSet<>();
        try {
            JSONArray on = new JSONArray(Api.get("/rest/v1/presence_publique?en_ligne=eq.true&select=id"
                    + (partout ? "" : "&pays_code=eq." + monPays)));
            for (int i = 0; i < on.length(); i++) enLigne.add(on.getJSONObject(i).optString("id"));
        } catch (Exception ignore) { }
        // Compatibilité dans les deux sens : sexe recherché, type de relation et choix du pays
        JSONArray a = new JSONArray(Api.get("/rest/v1/membres?sexe=eq." + moi.getString("cherche")
                + "&cherche=eq." + moi.getString("sexe") + "&type_relation=eq." + type
                + (partout ? "&or=(pays_code.eq." + monPays + ",tous_pays.is.true)" : "&pays_code=eq." + monPays)
                + "&statut=eq.actif&en_couple=eq.false&id=neq." + me
                + "&select=id,prenom,age,taille_cm,profession,description,pays,pays_code&order=pays.asc,cree_le.desc"));
        // Mon pays en premier, puis les autres par ordre alphabétique
        java.util.ArrayList<JSONObject> profils = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).optString("pays_code").equals(monPays)) profils.add(a.getJSONObject(i));
        for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).optString("pays_code").equals(monPays)) profils.add(a.getJSONObject(i));
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (JSONObject o : profils) ids.add(o.optString("id"));
        JSONObject ph = limite ? new JSONObject() : photos(ids);
        String titre = (moi.getString("cherche").equals("homme") ? "Hommes" : "Femmes")
                + (moi.getString("sexe").equals("homme") ? " qui cherchent un homme" : " qui cherchent une femme")
                + "\n" + (type.equals("deuxieme_epouse") ? "Deuxième épouse (polygamie)"
                : type.equals("sans_engagement") ? "Relation sans engagement" : "Relation sérieuse");
        runOnUiThread(() -> {
            if (disc) return;
            section.setText(titre);
            list.removeAllViews();
            if (profils.isEmpty()) list.addView(U.tv(this, "\nPersonne ne correspond pour le moment.", 16, false));
            String dernier = "";
            for (JSONObject o : profils) {
                String code = o.optString("pays_code");
                if (!code.equals(dernier)) {
                    dernier = code;
                    TextView p = U.tv(this, (code.length() == 2 ? U.drapeau(code) + " " : "") + o.optString("pays"), 15, true);
                    p.setTag("");
                    list.addView(p);
                }
                list.addView(ligne(o.optString("prenom"), ph.optString(o.optString("id")), enLigne.contains(o.optString("id")), apercu(o), () -> { if (limite) bloque(); else ouvrir(o.optString("id"), o.optString("prenom")); }));
            }
            filtrer();
        });
    }

    void discussions() throws Exception {
        JSONArray a = new JSONArray(Api.get("/rest/v1/conversations?or=(membre_a.eq." + me + ",membre_b.eq." + me
                + ")&statut=in.(ouverte,attente)&order=cree_le.desc&select=id,membre_a,membre_b,a:membres!membre_a(prenom),b:membres!membre_b(prenom)"));
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            ids.add(o.optString(o.optString("membre_a").equals(me) ? "membre_b" : "membre_a"));
        }
        JSONObject ph = photos(ids);
        runOnUiThread(() -> {
            list.removeAllViews();
            if (a.length() == 0) list.addView(U.tv(this, "\nAucune discussion ouverte.", 16, false));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                JSONObject autre = o.optString("membre_a").equals(me) ? o.optJSONObject("b") : o.optJSONObject("a");
                if (autre == null) continue;
                String cid = o.optString("id"), nom = autre.optString("prenom");
                list.addView(ligne(nom, ph.optString(o.optString(o.optString("membre_a").equals(me) ? "membre_b" : "membre_a")), false, "", () -> chat(cid, nom)));
            }
            filtrer();
        });
    }

    /** « 28 ans · 175 cm · Infirmière » puis la description (anciens membres : champs vides ignorés). */
    String apercu(JSONObject o) {
        StringBuilder b = new StringBuilder();
        int a = o.optInt("age", 0), t = o.optInt("taille_cm", 0);
        String p = o.isNull("profession") ? "" : o.optString("profession");
        String d = o.isNull("description") ? "" : o.optString("description");
        if (a > 0) b.append(a).append(" ans");
        if (t > 0) b.append(b.length() > 0 ? " · " : "").append(t).append(" cm");
        if (!p.isEmpty()) b.append(b.length() > 0 ? " · " : "").append(p);
        if (!d.isEmpty()) b.append(b.length() > 0 ? "\n" : "").append("« ").append(d).append(" »");
        return b.toString();
    }

    LinearLayout ligne(String titre, String photo, boolean enLigne, String sous, Runnable clic) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(U.dp(this, 12), U.dp(this, 12), U.dp(this, 12), U.dp(this, 12));
        U.blanc(h, 18);
        h.setTag((titre + " " + sous).toLowerCase());
        LinearLayout.LayoutParams marge = new LinearLayout.LayoutParams(-1, -2);
        marge.setMargins(0, U.dp(this, 5), 0, U.dp(this, 5));
        h.setLayoutParams(marge);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        U.rond(iv);
        Bitmap bm = photo.isEmpty() ? null : U.b64(photo);
        if (bm != null) iv.setImageBitmap(bm);
        android.view.View img = iv;
        if (bm == null) { // avatar
            TextView av = U.tv(this, moi != null && moi.optString("cherche").equals("femme") ? "👩" : "👨", 36, false);
            av.setGravity(Gravity.CENTER);
            img = av;
        }
        h.addView(img, new LinearLayout.LayoutParams(U.dp(this, 64), U.dp(this, 64)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(U.dp(this, 10), 0, 0, 0);
        LinearLayout l1 = new LinearLayout(this);
        l1.setGravity(Gravity.CENTER_VERTICAL);
        l1.addView(U.tv(this, titre, 18, true));
        if (enLigne) {
            TextView on = U.tv(this, "  ● en ligne", 12, false);
            on.setTextColor(0xFF22C55E);
            l1.addView(on);
        }
        col.addView(l1);
        if (!sous.isEmpty()) {
            TextView s = U.tv(this, sous, 13, false);
            s.setTextColor(U.MUTED);
            s.setMaxLines(4);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(s);
        }
        h.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        TextView fleche = U.tv(this, "›", 26, true);
        fleche.setTextColor(U.OR);
        h.addView(fleche);
        h.setOnClickListener(v -> clic.run());
        return h;
    }

    void chat(String cid, String nom) {
        startActivity(new Intent(this, ChatActivity.class).putExtra("cid", cid).putExtra("titre", nom));
    }

    void ouvrir(String autre, String nom) {
        Api.bg(() -> {
            try {
                boolean moiA = me.compareTo(autre) < 0;
                String a = moiA ? me : autre, b = moiA ? autre : me;
                JSONArray c = new JSONArray(Api.get("/rest/v1/conversations?membre_a=eq." + a + "&membre_b=eq." + b + "&select=id,statut"));
                String cid, st;
                if (c.length() == 0) {
                    JSONObject o = new JSONObject();
                    o.put("membre_a", a);
                    o.put("membre_b", b);
                    JSONArray r = new JSONArray(Api.post("/rest/v1/conversations", o.toString()));
                    cid = r.getJSONObject(0).getString("id");
                    st = "ouverte";
                } else {
                    cid = c.getJSONObject(0).getString("id");
                    st = c.getJSONObject(0).getString("statut");
                }
                if (!st.equals("ouverte") && !st.equals("attente")) { U.toast(this, "Cette discussion est fermée."); return; }
                runOnUiThread(() -> chat(cid, nom));
            } catch (Exception e) { U.toast(this, "Erreur : " + e.getMessage()); }
        });
    }
}
