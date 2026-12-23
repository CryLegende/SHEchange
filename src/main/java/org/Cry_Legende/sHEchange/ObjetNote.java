package org.Cry_Legende.sHEchange;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Un objet tel que le journal le note en texte : « 20x DIRT », « 1x BOOK (Main Dorée III) ».
 *
 * @param matiere nom de la matière en capitales
 * @param nom     nom donné à l'objet, ou null
 */
record ObjetNote(int quantite, String matiere, String nom) {

    /** Un objet, jusqu'au suivant ou à la fin : un nom peut contenir des virgules et des parenthèses. */
    private static final Pattern OBJET = Pattern.compile("(\\d{1,9})x ([A-Z0-9_]+)(?: \\((.*?)\\))?(?:, (?=\\d{1,9}x [A-Z0-9_]+)|$)",
            Pattern.DOTALL);

    /** Les objets d'un résumé du journal, vide si rien n'a été donné. */
    static List<ObjetNote> lire(String resume) {
        List<ObjetNote> out = new ArrayList<>();
        if (resume == null) {
            return out;
        }
        Matcher m = OBJET.matcher(resume);
        while (m.find()) {
            out.add(new ObjetNote(Integer.parseInt(m.group(1)), m.group(2), m.group(3)));
        }
        return out;
    }
}
