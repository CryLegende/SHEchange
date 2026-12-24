package org.Cry_Legende.sHEchange;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * Passage de l'argent entre les deux joueurs, tout ou rien : chaque mouvement réussi note son inverse ; au premier
 * refus de la banque, les inverses sont rejoués dans l'ordre contraire et rien n'a bougé.
 */
final class Transfert {

    private Transfert() {
    }

    /** Les comptes (Vault en jeu, une fausse banque dans les tests). Appelée sur le fil principal seulement. */
    interface Banque {
        boolean solde(int cote, double montant);

        boolean retirer(int cote, double montant);

        boolean deposer(int cote, double montant);
    }

    enum Issue {
        FAIT,
        /** Le joueur (cote) n'a plus assez d'argent : rien n'a bougé. */
        SOLDE_0,
        SOLDE_1,
        /** La banque a refusé un mouvement : tout a été remis comme avant. */
        REFUS
    }

    /**
     * Le joueur 0 donne « donne0 » au joueur 1 et le joueur 1 donne « donne1 » au joueur 0. Une erreur levée par la banque vaut un
     * refus, elle est rendue à « erreur » : ce qui a déjà bougé est remis comme avant.
     */
    static Issue argent(Banque banque, double donne0, double donne1, Consumer<RuntimeException> erreur) {
        Deque<Runnable> inverses = new ArrayDeque<>();
        try {
            if (donne0 > 0 && !banque.solde(0, donne0)) {
                return Issue.SOLDE_0;
            }
            if (donne1 > 0 && !banque.solde(1, donne1)) {
                return Issue.SOLDE_1;
            }
            if (bouger(banque, inverses, 0, -donne0)
                    && bouger(banque, inverses, 1, -donne1)
                    && bouger(banque, inverses, 1, donne0)
                    && bouger(banque, inverses, 0, donne1)) {
                return Issue.FAIT;
            }
        } catch (RuntimeException e) {
            erreur.accept(e);
        }
        while (!inverses.isEmpty()) {
            try {
                inverses.pop().run();
            } catch (RuntimeException e) {
                erreur.accept(e);
            }
        }
        return Issue.REFUS;
    }

    private static boolean bouger(Banque banque, Deque<Runnable> inverses, int cote, double montant) {
        if (montant == 0) {
            return true;
        }
        if (montant < 0) {
            if (!banque.retirer(cote, -montant)) {
                return false;
            }
            inverses.push(() -> banque.deposer(cote, -montant));
        } else {
            if (!banque.deposer(cote, montant)) {
                return false;
            }
            inverses.push(() -> banque.retirer(cote, montant));
        }
        return true;
    }
}
