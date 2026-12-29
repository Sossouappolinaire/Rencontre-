package bj.rencontre;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import org.json.*;
import java.util.*;

public class InscriptionActivity extends Activity {
    EditText nom, prenom, email, mdp, mdp2, wa, age, profession, desc;
    Spinner taille;
    static final int TAILLE_MIN = 100, TAILLE_MAX = 230, TAILLE_PAS = 1; // en cm
    Spinner pays, sexe, cherche, relation, zonePays;
    ImageView img;
    String photo;
    ArrayList<String[]> L = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.fenetre(this);
        ScrollView sv = new ScrollView(this);
        LinearLayout l = U.col(this);
        sv.addView(l);
        setContentView(sv);
        l.addView(U.header(this));
        l.addView(U.tv(this, "Créer mon compte", 20, true));

        img = new ImageView(this);
        img.setImageResource(android.R.drawable.ic_menu_camera);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        U.rond(img);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(U.dp(this, 120), U.dp(this, 120));
        ip.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        ip.setMargins(0, U.dp(this, 8), 0, U.dp(this, 8));
        l.addView(img, ip);
        Button bp = U.btn(this, "Ma photo de profil (réelle, pas d'IA)");
        bp.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(i, 1);
        });
        U.add(l, bp);

        nom = U.et(this, "Nom");
        prenom = U.et(this, "Prénom");
        email = U.et(this, "E-mail");
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        wa = U.et(this, "Numéro WhatsApp");
        wa.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        mdp = U.et(this, "Mot de passe (8 caractères minimum)");
        mdp.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        mdp2 = U.et(this, "Confirmer le mot de passe");
        mdp2.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        U.add(l, nom); U.add(l, prenom); U.add(l, email); U.add(l, mdp); U.add(l, mdp2);

        for (String c : Locale.getISOCountries()) {
            String n = new Locale("", c).getDisplayCountry(Locale.FRENCH);
            if (!n.isEmpty()) L.add(new String[]{c, n});
        }
        Collections.sort(L, (x, y) -> x[1].compareToIgnoreCase(y[1]));
        ArrayList<String> items = new ArrayList<>();
        for (String[] c : L) items.add(U.drapeau(c[0]) + "  " + c[1]);
        pays = new Spinner(this);
        pays.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        l.addView(U.tv(this, "Pays", 14, true));
        U.champ(pays);
        U.add(l, pays);
        U.add(l, wa);
        // L'indicatif et l'exemple de numéro suivent le pays choisi
        pays.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, android.view.View v, int pos, long id) {
                String r = L.get(pos)[0];
                wa.setHint("WhatsApp, ex : " + Telephone.exemple(InscriptionActivity.this, r));
            }
            @Override public void onNothingSelected(AdapterView<?> a) { }
        });

        sexe = new Spinner(this);
        sexe.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Je suis un homme", "Je suis une femme"}));
        cherche = new Spinner(this);
        cherche.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Je cherche un homme", "Je cherche une femme"}));
        cherche.setSelection(1);
        U.champ(sexe); U.champ(cherche);
        U.add(l, sexe);
        U.add(l, cherche);

        relation = new Spinner(this);
        relation.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Relation sérieuse", "Deuxième épouse (polygamie)", "Relation sans engagement (sexuelle)"}));
        zonePays = new Spinner(this);
        zonePays.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Dans mon pays seulement", "Peu importe le pays"}));
        U.champ(relation); U.champ(zonePays);
        l.addView(U.tv(this, "Type de relation recherché", 14, true));
        U.add(l, relation);
        l.addView(U.tv(this, "Où chercher ?", 14, true));
        U.add(l, zonePays);

        age = U.et(this, "Âge (18 ans minimum)");
        age.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        age.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
        ArrayList<String> tailles = new ArrayList<>();
        for (int cm = TAILLE_MIN; cm <= TAILLE_MAX; cm += TAILLE_PAS)
            tailles.add((cm / 100) + "m" + (cm % 100 == 0 ? "" : String.format(Locale.US, "%02d", cm % 100)));
        taille = new Spinner(this);
        taille.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, tailles));
        taille.setSelection((170 - TAILLE_MIN) / TAILLE_PAS);
        U.champ(taille);
        profession = U.et(this, "Profession");
        profession.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        desc = U.et(this, "Décris la personne que tu cherches : ses qualités, ses valeurs…");
        desc.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        desc.setMinLines(4);
        desc.setGravity(android.view.Gravity.TOP);
        desc.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        l.addView(U.tv(this, "À propos de toi", 14, true));
        U.add(l, age);
        l.addView(U.tv(this, "Taille", 14, true));
        U.add(l, taille);
        U.add(l, profession);
        l.addView(U.tv(this, "Les qualités que tu recherches", 14, true));
        U.add(l, desc);

        U.PBtn ok = U.inscription(this, "S'inscrire");
        ok.setOnClickListener(v -> envoyer(ok));
        U.add(l, ok);
        U.PBtn deja = U.pulse(this, "J'ai déjà un compte");
        deja.setOnClickListener(v -> startActivity(new Intent(this, ConnexionActivity.class)));
        U.add(l, deja);
    }

    static int nombre(EditText e) {
        try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return 0; }
    }

    void envoyer(U.PBtn ok) {
        String[] p = L.get(pays.getSelectedItemPosition());
        if (photo == null || nom.getText().toString().trim().isEmpty() || prenom.getText().toString().trim().isEmpty()
                || !android.util.Patterns.EMAIL_ADDRESS.matcher(email.getText().toString().trim()).matches() || wa.getText().toString().trim().isEmpty()) {
            U.erreur(this, "Remplis tous les champs avec un e-mail valide et ajoute ta photo.");
            return;
        }
        String num = Telephone.valider(this, wa.getText().toString(), p[0]);
        if (num == null) {
            U.erreur(this, "Numéro WhatsApp invalide pour " + p[1] + ". Exemple : " + Telephone.exemple(this, p[0]) + " (numéro mobile).");
            return;
        }
        if (mdp.getText().toString().length() < 8) { U.erreur(this, "Le mot de passe doit contenir 8 caractères minimum."); return; }
        if (!mdp.getText().toString().equals(mdp2.getText().toString())) { U.erreur(this, "Les deux mots de passe sont différents."); return; }
        int a = nombre(age), t = TAILLE_MIN + taille.getSelectedItemPosition() * TAILLE_PAS;
        if (a < 18 || a > 99) { U.erreur(this, "L'inscription est réservée aux personnes de 18 ans et plus."); return; }
        if (profession.getText().toString().trim().isEmpty()) { U.erreur(this, "Indique ta profession."); return; }
        if (desc.getText().toString().trim().length() < 10) { U.erreur(this, "Décris en quelques mots les qualités que tu recherches."); return; }
        JSONObject o = new JSONObject();
        try {
            o.put("nom", nom.getText().toString().trim());
            o.put("prenom", prenom.getText().toString().trim());
            o.put("pays", p[1]);
            o.put("pays_code", p[0]);
            o.put("email", email.getText().toString().trim());
            o.put("whatsapp", num);
            o.put("sexe", sexe.getSelectedItemPosition() == 0 ? "homme" : "femme");
            o.put("cherche", cherche.getSelectedItemPosition() == 0 ? "homme" : "femme");
            o.put("type_relation", new String[]{"serieuse", "deuxieme_epouse", "sans_engagement"}[relation.getSelectedItemPosition()]);
            o.put("tous_pays", zonePays.getSelectedItemPosition() == 1);
            o.put("photo_url", photo);
            o.put("mdp", mdp.getText().toString());
            o.put("age", a);
            o.put("taille_cm", t);
            o.put("profession", profession.getText().toString().trim());
            o.put("description", desc.getText().toString().trim());
        } catch (JSONException e) { return; }
        ok.start("Inscription");
        Api.bg(() -> {
            try {
                Api.call("POST", "/rest/v1/membres", o.toString(), "return=minimal");
                final String mail = o.optString("email");
                // Connexion automatique ; en cas d'échec, l'écran de connexion prend le relais
                String sid = null, jeton = null;
                try {
                    JSONObject s = new JSONObject(Api.call("POST", "/rest/v1/rpc/ouvrir_session",
                            new JSONObject().put("p_email", mail).put("p_mdp", o.optString("mdp")).toString(), null));
                    sid = s.getString("id");
                    jeton = s.getString("jeton");
                } catch (Exception ignore) { }
                final String id = sid, j = jeton;
                runOnUiThread(() -> ok.succes(() -> {
                    if (id != null && j != null) {
                        U.setJeton(this, j);
                        U.setId(this, id);
                        startActivity(new Intent(this, MainActivity.class).putExtra("auto", true)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                    } else startActivity(new Intent(this, ConnexionActivity.class).putExtra("email", mail).putExtra("nouveau", true));
                    finish();
                }));
            } catch (Exception e) {
                String m = String.valueOf(e.getMessage());
                if (m.contains("membres_email_uq")) U.erreur(this, "Cet e-mail est déjà inscrit. Appuie sur « J'ai déjà un compte » pour te connecter.");
                else U.erreur(this, "Inscription impossible : " + U.msg(e, "erreur réseau, réessaie."));
                runOnUiThread(ok::stop);
            }
        });
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        if (rq == 1 && rs == RESULT_OK && d != null && d.getData() != null) {
            try {
                android.graphics.Bitmap bm = U.decode(this, d.getData(), 400);
                img.setImageBitmap(bm);
                photo = U.enc(bm);
            } catch (Exception e) { U.erreur(this, "Photo illisible."); }
        }
    }
}
