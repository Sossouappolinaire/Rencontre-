package bj.rencontre;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;

public class AdminActivity extends Activity {
    LinearLayout root, zone;
    byte[] apk;
    TextView apkNom;
    String admId = "", admMdp = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.fenetre(this);
        root = U.col(this);
        setContentView(root);
        String aid = getIntent().getStringExtra("aid"), amdp = getIntent().getStringExtra("amdp");
        if (aid != null && amdp != null) { admId = aid; admMdp = amdp; tableau(); }
        else login();
    }

    void login() {
        root.removeAllViews();
        root.addView(U.header(this));
        root.addView(U.tv(this, "Espace administrateur", 20, true));
        EditText idf = U.et(this, "Identifiant");
        EditText mdp = U.et(this, "Mot de passe");
        mdp.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        U.PBtn ok = U.connexion(this, "Connexion");
        ok.setOnClickListener(v -> {
            ok.start("Connexion");
            Api.bg(() -> {
                try {
                    JSONObject o = new JSONObject();
                    admId = idf.getText().toString().trim();
                    admMdp = mdp.getText().toString();
                    o.put("p_identifiant", idf.getText().toString().trim());
                    o.put("p_mdp", mdp.getText().toString());
                    String r = Api.call("POST", "/rest/v1/rpc/admin_login", o.toString(), null);
                    if (r.trim().equals("true")) runOnUiThread(() -> ok.succes(this::tableau));
                    else { U.erreur(this, "Identifiants incorrects."); runOnUiThread(ok::stop); }
                } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); runOnUiThread(ok::stop); }
            });
        });
        U.add(root, idf); U.add(root, mdp);
        U.add(root, ok);
        U.add(root, U.accueil(this));
        U.add(root, U.retour(this));
    }

    void tableau() {
        root.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tete = U.bandeau(this, "Bonjour, Administrateur 👋", "Panneau de gestion Kouamé rencontre");
        tete.setPadding(U.dp(this, 10), U.dp(this, 16), U.dp(this, 10), U.dp(this, 10));
        tete.addView(U.tuiles(this, new String[]{"✅", "👥", "🟢", "💬"},
                new String[]{"Validations", "Membres", "En ligne", "Discussions"},
                new Runnable[]{this::validations, this::membres, this::enLigne, this::discussions}));
        tete.addView(U.tuiles(this, new String[]{"⬆", "📣", "🔑", "🏠"},
                new String[]{"Version", "Telegram", "Clé API", "Accueil"},
                new Runnable[]{this::version, this::telegram, this::cleApi, () -> {
                    startActivity(new Intent(this, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK));
                    finish();
                }}));
        page.addView(tete);
        zone = new LinearLayout(this);
        zone.setOrientation(LinearLayout.VERTICAL);
        zone.setPadding(U.dp(this, 3), 0, U.dp(this, 3), U.dp(this, 16));
        page.addView(zone);
        sv.addView(page);
        root.addView(sv);
        validations();
    }

    View carte(Bitmap photo, String titre, String sous, String[] noms, Runnable[] actions) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(U.fond(0xFFFFFFFF, U.dp(this, 18)));
        c.setElevation(U.dp(this, 3));
        int p = U.dp(this, 12);
        c.setPadding(p, p, p, p);
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        if (photo != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(photo);
            iv.setOnClickListener(v -> { // photo en grand
                ImageView grand = new ImageView(this);
                grand.setAdjustViewBounds(true);
                grand.setImageBitmap(photo);
                new android.app.AlertDialog.Builder(this).setView(grand).setPositiveButton("Fermer", null).show();
            });
            h.addView(iv, new LinearLayout.LayoutParams(U.dp(this, 64), U.dp(this, 64)));
        }
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(p, 0, 0, 0);
        t.addView(U.tv(this, titre, 16, true));
        t.addView(U.tv(this, sous, 13, false));
        h.addView(t);
        c.addView(h);
        LinearLayout bt = new LinearLayout(this);
        for (int i = 0; i < noms.length; i++) {
            Button x = U.btn(this, noms[i]);
            x.setTextSize(12);
            Runnable a = actions[i];
            x.setOnClickListener(v -> a.run());
            if (noms.length > 2) bt.addView(x, new LinearLayout.LayoutParams(-1, -2));
            else bt.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (noms.length > 2) bt.setOrientation(LinearLayout.VERTICAL);
        c.addView(bt);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, U.dp(this, 8));
        c.setLayoutParams(lp);
        return c;
    }

    void afficher(JSONArray a, String vide, java.util.function.Function<JSONObject, View> f) {
        runOnUiThread(() -> {
            zone.removeAllViews();
            if (a.length() == 0) zone.addView(U.tv(this, "\n" + vide, 16, false));
            for (int i = 0; i < a.length(); i++) zone.addView(f.apply(a.optJSONObject(i)));
        });
    }

    void validations() {
        Api.bg(() -> {
            try {
                JSONArray codes = new JSONArray(Api.call("POST", "/rest/v1/rpc/admin_a_valider", creds().toString(), null));
                JSONArray videos = new JSONArray(Api.call("POST", "/rest/v1/rpc/admin_videos", creds().toString(), null));
                runOnUiThread(() -> {
                    zone.removeAllViews();
                    zone.addView(U.tv(this, "\nComptes à confirmer : " + codes.length(), 16, true));
                    if (codes.length() == 0) zone.addView(U.tv(this, "Aucun compte en attente.", 14, false));
                    java.util.HashSet<String> attente = new java.util.HashSet<>();
                    for (int i = 0; i < codes.length(); i++) {
                        JSONObject o = codes.optJSONObject(i);
                        String id = o.optString("id"), nom = o.optString("prenom") + " " + o.optString("nom");
                        attente.add(id);
                        boolean envoye = o.optString("statut").equals("code_envoye");
                        boolean video = o.optBoolean("video_ok"), dispo = o.optBoolean("video_dispo");
                        String type = o.optString("type_relation");
                        String infos = o.optInt("age") + " ans · " + o.optInt("taille_cm") + " cm · " + o.optString("profession")
                                + "\n" + o.optString("pays") + " · " + o.optString("sexe") + " cherche " + o.optString("cherche")
                                + "\n" + (type.equals("deuxieme_epouse") ? "Deuxième épouse" : type.equals("sans_engagement") ? "Sans engagement" : "Relation sérieuse")
                                + (o.optBoolean("tous_pays") ? " · tous pays" : " · son pays")
                                + "\nWhatsApp : +" + o.optString("whatsapp") + "\n" + o.optString("email")
                                + "\n« " + o.optString("description") + " »"
                                + (!video ? "\n⏳ vidéo pas encore envoyée"
                                : dispo ? "\n🎥 vidéo reçue" : "\n🎥 vidéo déjà enregistrée sur ton téléphone")
                                + (envoye ? "\n💬 code envoyé, en attente de saisie" : "");
                        java.util.ArrayList<String> noms = new java.util.ArrayList<>();
                        java.util.ArrayList<Runnable> acts = new java.util.ArrayList<>();
                        if (dispo) { noms.add("▶ Voir la vidéo"); acts.add(() -> lireVideo(id, nom)); }
                        if (video) { noms.add(envoye ? "📨 Renvoyer le code" : "📨 Envoyer le code de confirmation"); acts.add(() -> envoyerCode(id)); }
                        noms.add("✖ Refuser");
                        acts.add(() -> refuser(id, nom));
                        zone.addView(carte(U.b64(o.optString("photo_url")), nom, infos,
                                noms.toArray(new String[0]), acts.toArray(new Runnable[0])));
                    }
                    for (int i = 0; i < videos.length(); i++) {
                        JSONObject o = videos.optJSONObject(i);
                        String id = o.optString("id"), nom = o.optString("prenom") + " " + o.optString("nom");
                        if (attente.contains(id)) continue;
                        zone.addView(carte(U.b64(o.optString("photo_url")), nom,
                                o.optString("pays") + " · " + o.optString("sexe") + "\nNouvelle vidéo",
                                new String[]{"▶ Voir la vidéo"},
                                new Runnable[]{() -> lireVideo(id, nom)}));
                    }
                    zone.addView(U.tv(this, "Quand tu ouvres une vidéo, elle est enregistrée sur ton téléphone puis supprimée du serveur.", 12, false));
                });
            } catch (Exception e) { U.erreur(this, "Erreur : " + U.msg(e, "réseau.")); }
        });
    }

    /**
     * Télécharge la vidéo, l'enregistre sur le téléphone de l'administrateur, puis la supprime du serveur
     * (fichier + lien en base) et la lit. Si l'enregistrement sur le téléphone échoue, rien n'est supprimé.
     */
    void lireVideo(String id, String nom) {
        U.toast(this, "Téléchargement de la vidéo…");
        Api.bg(() -> {
            Uri local;
            String url;
            try {
                String fichier = nom.replaceAll("[^A-Za-z0-9]+", "_") + "_" + System.currentTimeMillis() + ".mp4";
                url = new org.json.JSONTokener(Api.call("POST", "/rest/v1/rpc/admin_video_url", creds().put("p_id", id).toString(), null)).nextValue().toString();
                local = sauvegarder(url, fichier);
            } catch (Exception e) {
                U.erreur(this, "La vidéo n'a pas pu être enregistrée sur ton téléphone (elle reste sur le serveur) :\n" + U.msg(e, "erreur inconnue."));
                return;
            }
            final String lien = url;
            runOnUiThread(() -> startActivity(new Intent(this, LecteurActivity.class)
                    .putExtra("uri", local.toString()).putExtra("titre", nom).putExtra("url", lien)
                    .putExtra("id", id).putExtra("aid", admId).putExtra("amdp", admMdp)));
        });
    }

    /** Android 10+ : dossier Films/KouameRencontre (visible dans la galerie). Android 7 à 9 : dossier Films de l'application. */
    Uri sauvegarder(String url, String nom) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Video.Media.DISPLAY_NAME, nom);
            cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/KouameRencontre");
            cv.put(MediaStore.Video.Media.IS_PENDING, 1);
            Uri u = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
            if (u == null) throw new IOException("Stockage du téléphone indisponible.");
            try (OutputStream o = getContentResolver().openOutputStream(u)) {
                Api.download(url, o);
            } catch (Exception e) {
                getContentResolver().delete(u, null, null);
                throw e;
            }
            ContentValues fin = new ContentValues();
            fin.put(MediaStore.Video.Media.IS_PENDING, 0);
            getContentResolver().update(u, fin, null, null);
            return u;
        }
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) throw new IOException("Stockage du téléphone indisponible.");
        dir.mkdirs();
        File f = new File(dir, nom);
        try (OutputStream o = new FileOutputStream(f)) {
            Api.download(url, o);
        } catch (Exception e) {
            f.delete();
            throw e;
        }
        return Uri.fromFile(f);
    }

    /** Génère le code côté serveur puis ouvre WhatsApp : l'administrateur envoie lui-même le message. */
    void envoyerCode(String id) {
        Api.bg(() -> {
            try {
                JSONObject q = new JSONObject().put("action", "activation").put("id", id).put("manuel", true)
                        .put("aid", getIntent().getStringExtra("aid")).put("amdp", getIntent().getStringExtra("amdp"));
                JSONObject r = new JSONObject(Api.call("POST", "/functions/v1/envoyer-connexion", q.toString(), null));
                validations();
                String num = r.optString("whatsapp").replaceAll("[^0-9]", "");
                String msg = r.optString("message");
                if (num.isEmpty() || msg.isEmpty()) { U.erreur(this, "Numéro ou message introuvable."); return; }
                Uri u = Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(msg));
                runOnUiThread(() -> {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
                    catch (Exception e) { U.erreur(this, "WhatsApp indisponible."); }
                });
            } catch (Exception e) { U.erreur(this, "Erreur : " + U.msg(e, "réseau.")); }
        });
    }

    void refuser(String id, String nom) {
        runOnUiThread(() -> new android.app.AlertDialog.Builder(this)
                .setTitle("Refuser ce compte ?")
                .setMessage(nom + " ne pourra plus utiliser l'application.")
                .setPositiveButton("Refuser", (d, w) -> Api.bg(() -> {
                    try {
                        if (actionMembre("admin_rejeter", id)) U.toast(this, "Compte refusé.");
                        else U.erreur(this, "Action impossible.");
                    } catch (Exception e) { U.erreur(this, "Erreur : " + U.msg(e, "réseau.")); }
                    validations();
                }))
                .setNegativeButton("Annuler", null).show());
    }

    void statut(String id, String s) {
        Api.bg(() -> {
            try {
                String r = Api.call("POST", "/rest/v1/rpc/admin_statut", creds().put("p_id", id).put("p_statut", s).toString(), null);
                if (!r.trim().equals("true")) { U.erreur(this, "Action refusée (compte déjà traité ?)."); validations(); return; }
                validations();
                if (s.equals("actif")) whatsappMembre(id, "Bonjour %s 💞, ton compte Kouamé rencontre est confirmé et activé ✅. Tu peux maintenant découvrir les profils.");
            } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); }
        });
    }

    /** Ouvre WhatsApp sur la conversation du membre avec un message prérempli (%s = prénom). */
    void whatsappMembre(String id, String modele) {
        try {
            JSONObject r = new JSONObject(Api.call("POST", "/rest/v1/rpc/admin_whatsapp", creds().put("p_id", id).toString(), null));
            String num = r.optString("whatsapp").replaceAll("[^0-9]", "");
            if (num.isEmpty()) { U.erreur(this, "Numéro WhatsApp introuvable."); return; }
            String msg = String.format(modele, r.optString("prenom"));
            Uri u = Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(msg));
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
                catch (Exception e) { U.erreur(this, "WhatsApp indisponible."); }
            });
        } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); }
    }

    String libelleStatut(String s) {
        switch (s) {
            case "demande_code": return "⏳ à valider (code WhatsApp)";
            case "code_envoye": return "💬 code envoyé, en attente de saisie";
            case "attente_video": return "🎥 vidéo à envoyer";
            case "attente_validation": return "⏳ à valider";
            case "actif": return "✅ actif";
            case "refuse": return "🚫 rejeté";
            default: return s;
        }
    }

    /** Action admin sur un membre via une fonction réservée à l'administrateur ; true si acceptée. */
    boolean actionMembre(String fonction, String id) throws Exception {
        return Api.call("POST", "/rest/v1/rpc/" + fonction, creds().put("p_id", id).toString(), null).trim().equals("true");
    }

    void discussions() {
        Api.bg(() -> {
            try {
                String j = Api.call("POST", "/rest/v1/rpc/admin_ouvrir_session", creds().toString(), null).trim();
                Api.jetonAdmin = j.equals("null") ? null : j.replace("\"", "");
                JSONArray a = new JSONArray(Api.get("/rest/v1/conversations?order=cree_le.desc&select=id,cree_le,statut,accord_a,accord_b,a:membres!membre_a(prenom),b:membres!membre_b(prenom)"));
                afficher(a, "Aucune discussion.", o -> {
                    String nA = o.optJSONObject("a").optString("prenom"), nB = o.optJSONObject("b").optString("prenom");
                    String st = o.optString("statut").equals("accord") ? "💑 Couple confirmé"
                            : o.optString("statut").equals("attente") ? "⏳ Les deux sont d'accord : à confirmer"
                            : o.optString("statut").equals("rejetee") ? "❌ Rejetée" : "💬 En cours";
                    String cid = o.optString("id");
                    return carte(null, nA + " ↔ " + nB, "Créée le " + U.heure(o.optString("cree_le")) + "\n" + st,
                            o.optString("statut").equals("attente") ? new String[]{"Ouvrir la discussion", "Confirmer le couple", "Refuser"} : new String[]{"Ouvrir la discussion"},
                            o.optString("statut").equals("attente") ? new Runnable[]{() -> startActivity(new Intent(this, ChatActivity.class)
                                    .putExtra("cid", cid).putExtra("titre", nA + " ↔ " + nB).putExtra("ro", true)), () -> confirmerCouple(cid, true), () -> confirmerCouple(cid, false)}
                            : new Runnable[]{() -> startActivity(new Intent(this, ChatActivity.class)
                                    .putExtra("cid", cid).putExtra("titre", nA + " ↔ " + nB).putExtra("ro", true))});
                });
            } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); }
        });
    }

    void confirmerCouple(String cid, boolean oui) {
        Api.bg(() -> {
            try {
                if (Api.call("POST", "/rest/v1/rpc/admin_confirmer_couple", creds().put("p_id", cid).put("p_oui", oui).toString(), null).trim().equals("true")) { U.toast(this, oui ? "Couple confirmé." : "Couple refusé."); runOnUiThread(this::discussions); }
                else U.erreur(this, "Impossible : l'un des deux est peut-être déjà en couple.");
            } catch (Exception e) { U.erreur(this, "Erreur réseau."); }
        });
    }

    JSONObject creds() throws JSONException {
        return new JSONObject().put("p_identifiant", admId).put("p_mdp", admMdp);
    }

    // ---------- Membres en ligne (tous pays) ----------
    void enLigne() {
        Api.bg(() -> {
            try {
                JSONObject r = new JSONObject(Api.call("POST", "/rest/v1/rpc/admin_en_ligne", creds().toString(), null));
                JSONArray a = r.optJSONArray("en_ligne");
                if (a == null) a = new JSONArray();
                final JSONArray L = a;
                final int total = r.optInt("total");
                runOnUiThread(() -> {
                    zone.removeAllViews();
                    zone.addView(U.tv(this, "\n🟢 " + L.length() + " en ligne sur " + total + " membre(s) actif(s)", 16, true));
                    if (L.length() == 0) zone.addView(U.tv(this, "\nPersonne en ligne pour le moment.", 14, false));
                    for (int i = 0; i < L.length(); i++) {
                        JSONObject o = L.optJSONObject(i);
                        String drap = o.optString("pays_code").length() == 2 ? U.drapeau(o.optString("pays_code")) + " " : "";
                        zone.addView(U.tv(this, "\n● " + o.optString("prenom") + " " + o.optString("nom") + "  —  " + drap + o.optString("pays"), 15, false));
                    }
                    U.PBtn rf = U.pulse(this, "Actualiser");
                    rf.setOnClickListener(v -> enLigne());
                    U.add(zone, rf);
                });
            } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); }
        });
    }

    // ---------- Membres inscrits ----------
    void membres() {
        Api.bg(() -> {
            try {
                JSONArray a = new JSONArray(Api.call("POST", "/rest/v1/rpc/admin_membres", creds().toString(), null));
                int on = 0;
                for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).optBoolean("en_ligne")) on++;
                final int n = on;
                runOnUiThread(() -> {
                    zone.removeAllViews();
                    zone.addView(U.tv(this, "\n👥 " + a.length() + " membre(s) inscrit(s)  ·  🟢 " + n + " en ligne\n", 16, true));
                    String groupe = "";
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.optJSONObject(i);
                        String g = (o.optString("cherche").equals("homme") ? "Cherchent un homme" : "Cherchent une femme")
                                + " · " + o.optString("pays");
                        if (!g.equals(groupe)) { groupe = g; zone.addView(U.tv(this, "\n" + g, 15, true)); }
                        String type = o.optString("type_relation").equals("deuxieme_epouse") ? "Deuxième épouse"
                                : o.optString("type_relation").equals("sans_engagement") ? "Sans engagement" : "Relation sérieuse";
                        String id = o.optString("id"), st = o.optString("statut"), nom = o.optString("prenom") + " " + o.optString("nom");
                        String drap = o.optString("pays_code").length() == 2 ? U.drapeau(o.optString("pays_code")) + " " : "";
                        java.util.ArrayList<String> noms = new java.util.ArrayList<>();
                        java.util.ArrayList<Runnable> acts = new java.util.ArrayList<>();
                        if (st.equals("demande_code") || st.equals("code_envoye")) {
                            noms.add("📋 Vérifier");
                            acts.add(this::validations);
                        }
                        noms.add("💬");
                        acts.add(() -> Api.bg(() -> whatsappMembre(id, "Bonjour %s 👋, c'est l'équipe Kouamé rencontre.")));
                        if (!st.equals("refuse")) {
                            noms.add("🚫 Rejeter");
                            acts.add(() -> new android.app.AlertDialog.Builder(this)
                                    .setTitle("Rejeter ce compte ?")
                                    .setMessage(nom + " ne pourra plus utiliser l'application.")
                                    .setPositiveButton("Rejeter", (d, w) -> Api.bg(() -> traiter("admin_rejeter", id, "Compte rejeté.")))
                                    .setNegativeButton("Annuler", null).show());
                        }
                        noms.add("🗑");
                        acts.add(() -> new android.app.AlertDialog.Builder(this)
                                .setTitle("Supprimer définitivement ?")
                                .setMessage(nom + " sera supprimé(e) avec ses discussions. Cette action est irréversible.")
                                .setPositiveButton("Supprimer", (d, w) -> Api.bg(() -> traiter("admin_supprimer", id, "Compte supprimé.")))
                                .setNegativeButton("Annuler", null).show());
                        zone.addView(carte(null, (o.optBoolean("en_ligne") ? "🟢 " : "⚪ ") + nom,
                                drap + o.optString("pays") + " · " + o.optString("sexe") + "\n" + type
                                        + (o.optBoolean("tous_pays") ? " · tous pays" : "") + "\n" + libelleStatut(st),
                                noms.toArray(new String[0]), acts.toArray(new Runnable[0])));
                    }
                });
            } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); }
        });
    }

    void traiter(String fonction, String id, String ok) {
        try {
            if (actionMembre(fonction, id)) U.toast(this, ok); else U.erreur(this, "Action impossible.");
        } catch (Exception e) { U.erreur(this, "Erreur réseau. Vérifie ta connexion puis réessaie."); }
        membres();
    }

    // ---------- Clé API d'envoi (Norasend) ----------
    /** Code d'accès de l'IA qui répond pour les comptes de test (enregistré côté serveur). */
    void codeIa() {
        zone.addView(U.tv(this, "\nCode IA des comptes de test", 16, true));
        EditText code = U.et(this, "Coller le code d'accès");
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        U.add(zone, code);
        U.PBtn ok = U.valider(this, "Enregistrer le code IA");
        U.add(zone, ok);
        ok.setOnClickListener(v -> {
            String c = code.getText().toString().trim();
            if (c.length() < 4) { U.erreur(this, "Colle le code complet."); return; }
            ok.start("Enregistrement");
            Api.bg(() -> {
                try {
                    String r = Api.call("POST", "/rest/v1/rpc/admin_definir_code_ia", creds().put("p_code", c).toString(), null);
                    if (r.trim().equals("true")) runOnUiThread(() -> { code.setText(""); ok.succes(null); });
                    else { U.erreur(this, "Code refusé."); runOnUiThread(ok::stop); }
                } catch (Exception e) {
                    U.erreur(this, "Erreur : " + U.msg(e, "réseau."));
                    runOnUiThread(ok::stop);
                }
            });
        });
    }

    void cleApi() {
        zone.removeAllViews();
        codeIa();
        zone.addView(U.tv(this, "\nClé API Norasend", 16, true));
        TextView actuelle = U.tv(this, "Chargement…", 14, false);
        zone.addView(actuelle);
        EditText cle = U.et(this, "Coller la nouvelle clé (nrs_…)");
        cle.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        U.add(zone, cle);
        U.PBtn ok = U.valider(this, "Enregistrer la clé");
        U.add(zone, ok);
        etatCle(actuelle);
        ok.setOnClickListener(v -> {
            String c = cle.getText().toString().trim();
            if (!c.startsWith("nrs_")) { U.erreur(this, "La clé Norasend commence par « nrs_ »."); return; }
            ok.start("Enregistrement");
            Api.bg(() -> {
                try {
                    String r = Api.call("POST", "/rest/v1/rpc/admin_definir_cle", creds().put("p_cle", c).toString(), null);
                    if (!r.trim().equals("true")) {
                        U.erreur(this, "Clé refusée : vérifie que tu l'as copiée en entier.");
                        runOnUiThread(ok::stop);
                        return;
                    }
                    runOnUiThread(() -> { cle.setText(""); ok.succes(null); });
                    etatCle(actuelle);
                } catch (Exception e) {
                    U.erreur(this, "Erreur : " + U.msg(e, "réseau."));
                    runOnUiThread(ok::stop);
                }
            });
        });
    }

    void etatCle(TextView t) {
        Api.bg(() -> {
            try {
                JSONObject r = new JSONObject(Api.call("POST", "/rest/v1/rpc/admin_etat_cle", creds().toString(), null));
                String a = r.optString("apercu");
                String txt = a.isEmpty() ? "Aucune clé enregistrée."
                        : "Clé actuelle : " + a + "\nModifiée le " + U.heure(r.optString("maj_le")) + " (UTC)";
                runOnUiThread(() -> t.setText(txt));
            } catch (Exception e) { runOnUiThread(() -> t.setText("Impossible de lire l'état de la clé.")); }
        });
    }

    // ---------- Canal Telegram ----------
    JSONObject creds2() throws JSONException { return new JSONObject().put("identifiant", admId).put("mdp", admMdp); }

    String tg(String action, String chat) throws Exception {
        JSONObject o = creds2().put("action", action);
        if (chat != null) o.put("chat_id", chat);
        return Api.call("POST", "/functions/v1/telegram-canaux", o.toString(), null);
    }

    String tgToken(String token) throws Exception {
        return Api.call("POST", "/functions/v1/telegram-canaux", creds2().put("action", "token").put("token", token).toString(), null);
    }

    String err(Exception e, String def) {
        try { return new JSONObject(e.getMessage()).optString("erreur", def); } catch (Exception x) { return def; }
    }

    void telegram() {
        runOnUiThread(() -> {
            zone.removeAllViews();
            zone.addView(U.tv(this, "\nBot Telegram", 16, true));
            EditText tok = U.et(this, "API token du bot (vide = inchangé)");
            U.add(zone, tok);
            U.PBtn sv = U.valider(this, "Enregistrer le bot (active la lecture)");
            U.add(zone, sv);
            zone.addView(U.tv(this, "\nCanaux et groupes suivis", 16, true));
            zone.addView(U.tv(this, "Ajoute le bot comme administrateur du canal (ou membre du groupe), puis entre ici l'ID ou le @nom.", 12, false));
            EditText can = U.et(this, "ID ou @nom du canal / groupe");
            U.add(zone, can);
            U.PBtn aj = U.connexion(this, "Ajouter");
            U.add(zone, aj);
            LinearLayout liste = new LinearLayout(this);
            liste.setOrientation(LinearLayout.VERTICAL);
            zone.addView(liste);
            Api.bg(() -> {
                try {
                    JSONObject r = new JSONObject(tg("etat", null));
                    if (r.optBoolean("token_defini")) runOnUiThread(() -> tok.setHint("Bot " + r.optString("bot_nom") + " enregistré (vide = inchangé)"));
                } catch (Exception ignore) { }
            });
            chats(liste);
            sv.setOnClickListener(v -> {
                sv.start("Activation");
                Api.bg(() -> {
                    try {
                        String t = tok.getText().toString().trim();
                        if (t.isEmpty()) { U.erreur(this, "Colle le token du bot."); runOnUiThread(sv::stop); return; }
                        tgToken(t);
                        U.toast(this, "Bot enregistré, lecture des messages activée.");
                        runOnUiThread(() -> { tok.setText(""); sv.succes(null); });
                    } catch (Exception e) { U.erreur(this, err(e, "Erreur réseau.")); runOnUiThread(sv::stop); }
                });
            });
            aj.setOnClickListener(v -> {
                String c = can.getText().toString().trim();
                if (c.isEmpty()) return;
                aj.start("Ajout");
                Api.bg(() -> {
                    try {
                        tg("ajouter", c);
                        runOnUiThread(() -> { can.setText(""); aj.succes(null); });
                        chats(liste);
                    } catch (Exception e) { U.erreur(this, err(e, "Erreur réseau.")); runOnUiThread(aj::stop); }
                });
            });
        });
    }

    void chats(LinearLayout liste) {
        Api.bg(() -> {
            try {
                JSONArray a = new JSONArray(tg("liste", null));
                runOnUiThread(() -> {
                    liste.removeAllViews();
                    if (a.length() == 0) liste.addView(U.tv(this, "\nAucun canal ni groupe ajouté.", 14, false));
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.optJSONObject(i);
                        String id = o.optString("chat_id"), titre = o.optString("titre");
                        String type = o.optString("type").equals("channel") ? "Canal" : "Groupe";
                        View c = carte(null, titre, type + " · " + o.optInt("nb") + " message(s) reçus",
                                new String[]{"💬 Messages", "Retirer"},
                                new Runnable[]{() -> messagesChat(id, titre), () -> retirer(id, liste)});
                        liste.addView(c);
                    }
                });
            } catch (Exception e) { U.erreur(this, err(e, "Erreur réseau.")); }
        });
    }

    void retirer(String id, LinearLayout liste) {
        Api.bg(() -> {
            try { tg("supprimer", id); chats(liste); }
            catch (Exception e) { U.erreur(this, err(e, "Erreur réseau.")); }
        });
    }

    void messagesChat(String id, String titre) {
        Api.bg(() -> {
            try {
                JSONArray a = new JSONArray(tg("messages", id));
                runOnUiThread(() -> {
                    zone.removeAllViews();
                    zone.addView(U.tv(this, "\n💬 " + titre, 16, true));
                    U.PBtn rf = U.pulse(this, "Actualiser");
                    rf.setOnClickListener(v -> messagesChat(id, titre));
                    U.add(zone, rf);
                    U.add(zone, U.retour(this, "← Canaux et groupes", this::telegram));
                    if (a.length() == 0) zone.addView(U.tv(this, "\nAucun message reçu pour le moment.", 14, false));
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.optJSONObject(i);
                        zone.addView(U.tv(this, "\n" + o.optString("auteur") + "  ·  " + U.heure(o.optString("date")), 12, true));
                        zone.addView(U.tv(this, o.optString("texte"), 14, false));
                    }
                });
            } catch (Exception e) { U.erreur(this, err(e, "Erreur réseau.")); }
        });
    }

    // ---------- Publier une nouvelle version téléchargeable ----------
    void version() {
        apk = null;
        runOnUiThread(() -> {
            zone.removeAllViews();
            zone.addView(U.tv(this, "\nNouvelle version de l'application", 16, true));
            zone.addView(U.tv(this, "Le numéro doit être supérieur à celui de la version actuelle (versionCode dans app_build.gradle). Les membres la téléchargent depuis ⚙ Paramètres.", 12, false));
            EditText code = U.et(this, "Numéro de version (entier, ex : 2)");
            code.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            EditText nom = U.et(this, "Nom de version (ex : 1.1)");
            EditText notes = U.et(this, "Nouveautés (facultatif)");
            notes.setMinLines(3);
            notes.setGravity(Gravity.TOP);
            U.add(zone, code); U.add(zone, nom); U.add(zone, notes);
            U.PBtn choix = U.btn(this, "📦 Choisir le fichier .apk");
            choix.setOnClickListener(v -> {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*");
                startActivityForResult(i, 7);
            });
            U.add(zone, choix);
            apkNom = U.tv(this, "Aucun fichier choisi.", 13, false);
            zone.addView(apkNom);
            U.PBtn pub = U.inscription(this, "Publier la version");
            pub.setOnClickListener(v -> publier(pub, code, nom, notes));
            U.add(zone, pub);
        });
    }

    void publier(U.PBtn pub, EditText code, EditText nom, EditText notes) {
        int c;
        try { c = Integer.parseInt(code.getText().toString().trim()); } catch (Exception e) { c = 0; }
        final int vc = c;
        final String vn = nom.getText().toString().trim();
        if (vc <= 0 || vn.isEmpty() || apk == null) { U.erreur(this, "Numéro, nom et fichier .apk sont obligatoires."); return; }
        final byte[] data = apk;
        pub.start("Envoi");
        Api.bg(() -> {
            try {
                java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
                StringBuilder sb = new StringBuilder();
                for (byte x : md.digest(data)) sb.append(String.format("%02x", x));
                String fichier = "kouame-" + vc + "-" + System.currentTimeMillis() + ".apk";
                Api.upload("apk", fichier, data, "application/vnd.android.package-archive", false,
                        f -> runOnUiThread(() -> pub.setProgress(f)));
                JSONObject o = creds().put("p_code", vc).put("p_nom", vn)
                        .put("p_notes", notes.getText().toString().trim())
                        .put("p_url", Config.URL + "/storage/v1/object/public/apk/" + fichier)
                        .put("p_sha", sb.toString()).put("p_taille", data.length);
                String r = Api.call("POST", "/rest/v1/rpc/admin_publier_version", o.toString(), null);
                if (!r.trim().equals("true")) throw new java.io.IOException("{\"erreur\":\"Refusé (identifiants).\"}");
                U.toast(this, "Version " + vn + " publiée.");
                runOnUiThread(() -> pub.succes(this::version));
            } catch (Exception e) {
                U.erreur(this, err(e, "Échec : numéro déjà utilisé ou envoi impossible."));
                runOnUiThread(pub::stop);
            }
        });
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        if (rq == 7 && rs == RESULT_OK && d != null && d.getData() != null) {
            apk = null;
            if (apkNom != null) apkNom.setText("Lecture du fichier…");
            final Uri choisi = d.getData();
            Api.bg(() -> {
                try (java.io.InputStream in = getContentResolver().openInputStream(choisi);
                     java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    final byte[] lu = out.toByteArray();
                    runOnUiThread(() -> {
                        apk = lu;
                        if (apkNom != null) apkNom.setText("✔ " + String.format(java.util.Locale.FRANCE, "%.1f", lu.length / 1048576.0) + " Mo prêts à publier");
                    });
                } catch (Exception e) { U.erreur(this, "Fichier illisible."); }
            });
        }
    }
}
