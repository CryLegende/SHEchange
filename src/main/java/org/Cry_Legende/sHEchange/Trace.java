package org.Cry_Legende.sHEchange;

import java.util.ArrayList;
import java.util.List;

/**
 * La ligne de trace d'un échange fait, passée à la commande « journal » de config.yml (SHLogs par défaut). La base
 * de données reste l'historique complet : cette ligne n'en est qu'une copie lisible dans les fichiers du staff.
 */
final class Trace {

    /** Longueur maximale d'une ligne : 17 objets renommés tiennent largement. */
    static final int LONGUEUR_MAX = 4000;

    private Trace() {
    }

    /**
     * Ce qu'un joueur a donné, en une phrase : « 1 500 SHCoins, 100 EXP, 20x DIRT, 1x BOOK (Main Dorée III) ».
     *
     * @param argent texte de l'argent donné, ou null s'il n'en a pas donné
     * @param exp    texte de l'EXP donnée, ou null
     * @param objets résumé des objets donnés, ou null
     * @param rien   le mot à écrire quand il n'a rien donné
     */
    static String donne(String argent, String exp, String objets, String rien) {
        List<String> p = new ArrayList<>(3);
        if (argent != null && !argent.isBlank()) {
            p.add(argent);
        }
        if (exp != null && !exp.isBlank()) {
            p.add(exp);
        }
        if (objets != null && !objets.isBlank()) {
            p.add(objets);
        }
        return p.isEmpty() ? rien : String.join(", ", p);
    }

    /**
     * La commande prête à lancer : valeurs glissées, sans caractère de contrôle (un nom d'objet ne peut pas couper la
     * ligne ni ajouter une commande), coupée à {@link #LONGUEUR_MAX}. Vide si la commande de config est vide.
     */
    static String commande(String modele, Object... valeurs) {
        if (modele == null || modele.isBlank()) {
            return "";
        }
        String c = Textes.remplacer(modele, valeurs);
        StringBuilder sb = new StringBuilder(c.length());
        for (int i = 0; i < c.length(); i++) {
            char ch = c.charAt(i);
            sb.append(Character.isISOControl(ch) || ch == '§' ? ' ' : ch);
        }
        String out = sb.toString().strip();
        if (out.startsWith("/")) {
            out = out.substring(1);
        }
        return out.length() > LONGUEUR_MAX ? out.substring(0, LONGUEUR_MAX) : out;
    }
}
