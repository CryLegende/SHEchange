package org.Cry_Legende.sHEchange;

import java.util.ArrayList;
import java.util.List;

/**
 * Les cases d'objets d'un joueur dans un échange : ce sont les vrais objets, le menu n'en montre que des copies. Chaque
 * opération déplace des quantités sans en créer ni en perdre : ce qui entre vient de la pile passée, ce qui sort est
 * rendu à l'appelant. {@code T} est l'objet du jeu (ItemStack) ou un faux objet dans les tests.
 */
final class Offre<T> {

    /** Ce qu'il faut savoir d'un objet. Les copies sont des objets neufs : modifier l'une ne touche jamais l'autre. */
    interface Objets<T> {
        int quantite(T objet);

        int pileMax(T objet);

        boolean pareils(T a, T b);

        T copie(T objet, int quantite);
    }

    private final Objets<T> objets;
    private final List<T> cases;

    Offre(int taille, Objets<T> objets) {
        this.objets = objets;
        this.cases = new ArrayList<>(taille);
        for (int i = 0; i < taille; i++) {
            cases.add(null);
        }
    }

    int taille() {
        return cases.size();
    }

    /** L'objet de la case (le vrai, à ne pas modifier), ou null. */
    T objet(int i) {
        return cases.get(i);
    }

    boolean vide() {
        for (T o : cases) {
            if (o != null) {
                return false;
            }
        }
        return true;
    }

    /** Copies des objets posés, dans l'ordre des cases. */
    List<T> copies() {
        List<T> out = new ArrayList<>();
        for (T o : cases) {
            if (o != null) {
                out.add(objets.copie(o, objets.quantite(o)));
            }
        }
        return out;
    }

    /** Retire tout et le rend : l'offre est vide ensuite. */
    List<T> vider() {
        List<T> out = new ArrayList<>();
        for (int i = 0; i < cases.size(); i++) {
            T o = cases.set(i, null);
            if (o != null) {
                out.add(o);
            }
        }
        return out;
    }

    /**
     * Prend jusqu'à « n » objets de la case. Rend la pile prise (null si la case est vide), le reste reste dans la case.
     */
    T prendre(int i, int n) {
        T o = cases.get(i);
        if (o == null || n <= 0) {
            return null;
        }
        int q = objets.quantite(o);
        int pris = Math.min(n, q);
        if (pris == q) {
            cases.set(i, null);
            return o;
        }
        cases.set(i, objets.copie(o, q - pris));
        return objets.copie(o, pris);
    }

    /**
     * Pose jusqu'à « n » objets de la pile dans la case (vide, ou avec une pile pareille). Rend ce qui reste de la pile
     * (null si tout est posé) ; si la case contient autre chose, la pile revient entière.
     */
    T poser(int i, T pile, int n) {
        if (pile == null) {
            return null;
        }
        int q = objets.quantite(pile);
        T o = cases.get(i);
        int place;
        if (o == null) {
            place = objets.pileMax(pile);
        } else if (objets.pareils(o, pile)) {
            place = objets.pileMax(o) - objets.quantite(o);
        } else {
            return pile;
        }
        int pose = Math.min(Math.min(n, q), Math.max(0, place));
        if (pose <= 0) {
            return pile;
        }
        cases.set(i, objets.copie(pile, (o == null ? 0 : objets.quantite(o)) + pose));
        return pose == q ? null : objets.copie(pile, q - pose);
    }

    /**
     * Échange la case et la pile : la pile entre dans la case et l'ancien contenu est rendu. Refusé (pile rendue telle
     * quelle) si elle dépasse la taille d'une pile.
     */
    T echanger(int i, T pile) {
        if (pile == null || objets.quantite(pile) > objets.pileMax(pile)) {
            return pile;
        }
        T ancien = cases.get(i);
        cases.set(i, objets.copie(pile, objets.quantite(pile)));
        return ancien;
    }

    /** Quantité de cette pile qui entrerait dans l'offre (piles pareilles d'abord, puis cases vides). */
    int place(T pile) {
        if (pile == null) {
            return 0;
        }
        long place = 0;
        int max = objets.pileMax(pile);
        for (T o : cases) {
            if (o == null) {
                place += max;
            } else if (objets.pareils(o, pile)) {
                place += Math.max(0, objets.pileMax(o) - objets.quantite(o));
            }
        }
        return (int) Math.min(place, objets.quantite(pile));
    }

    /** Ajoute la pile : complète les piles pareilles, puis remplit les cases vides. Rend le reste (null : tout est entré). */
    T ajouter(T pile) {
        if (pile == null) {
            return null;
        }
        int reste = objets.quantite(pile);
        for (int i = 0; i < cases.size() && reste > 0; i++) {
            T o = cases.get(i);
            if (o != null && objets.pareils(o, pile)) {
                int pose = Math.min(reste, objets.pileMax(o) - objets.quantite(o));
                if (pose > 0) {
                    cases.set(i, objets.copie(o, objets.quantite(o) + pose));
                    reste -= pose;
                }
            }
        }
        for (int i = 0; i < cases.size() && reste > 0; i++) {
            if (cases.get(i) == null) {
                int pose = Math.min(reste, objets.pileMax(pile));
                cases.set(i, objets.copie(pile, pose));
                reste -= pose;
            }
        }
        return reste <= 0 ? null : objets.copie(pile, reste);
    }

    /** Remet dans une case vide ce qui n'a pas pu en sortir (reste d'un retrait vers l'inventaire). */
    void remettre(int i, T reste) {
        if (cases.get(i) != null) {
            throw new IllegalStateException("case " + i + " occupée");
        }
        cases.set(i, reste);
    }

    /** Quantité totale posée (contrôle des tests). */
    long total() {
        long n = 0;
        for (T o : cases) {
            if (o != null) {
                n += objets.quantite(o);
            }
        }
        return n;
    }
}
