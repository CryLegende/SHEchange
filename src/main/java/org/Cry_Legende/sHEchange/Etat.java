package org.Cry_Legende.sHEchange;

/**
 * État « prêt » des deux joueurs et compte à rebours. Indice 0 : celui qui a fait la demande, 1 : celui qui l'a
 * acceptée. Le compte à rebours ne tourne que si les deux sont prêts ; tout changement d'offre retire l'état prêt des
 * deux et l'arrête.
 */
final class Etat {

    private final boolean[] pret = new boolean[2];
    private int reste;

    boolean pret(int cote) {
        return pret[cote];
    }

    boolean decompte() {
        return reste > 0;
    }

    /** Secondes (répétitions) qui restent avant la fin du compte à rebours, 0 s'il ne tourne pas. */
    int reste() {
        return reste;
    }

    /**
     * Le joueur passe prêt ou ne l'est plus. Rend vrai si le compte à rebours vient de partir (les deux sont prêts).
     * Ne plus être prêt arrête le compte à rebours.
     */
    boolean basculer(int cote, int repetitions) {
        pret[cote] = !pret[cote];
        if (!pret[cote]) {
            reste = 0;
            return false;
        }
        if (pret[1 - cote]) {
            reste = Math.max(1, repetitions);
            return true;
        }
        return false;
    }

    /** Une offre a changé : plus personne n'est prêt. Rend vrai si un compte à rebours a été arrêté. */
    boolean offreChangee() {
        boolean arrete = reste > 0;
        pret[0] = false;
        pret[1] = false;
        reste = 0;
        return arrete;
    }

    /** Une seconde du compte à rebours passe. Rend vrai quand il arrive à zéro (l'échange se fait). */
    boolean seconde() {
        if (reste <= 0) {
            return false;
        }
        reste--;
        return reste == 0;
    }
}
