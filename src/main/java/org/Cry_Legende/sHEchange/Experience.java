package org.Cry_Legende.sHEchange;

import org.bukkit.entity.Player;

/**
 * EXP d'un joueur en points (formules vanilla). Le total est recalculé depuis le niveau et la barre, jamais lu dans
 * le score d'EXP du joueur, qui ne suit pas les niveaux donnés ou retirés par commande.
 */
final class Experience {

    private Experience() {
    }

    /** EXP totale du niveau 0 jusqu'au début de ce niveau. */
    static long pointsDuNiveau(int niveau) {
        long n = Math.max(0, niveau);
        if (n <= 16) {
            return n * n + 6 * n;
        }
        if (n <= 31) {
            return (5 * n * n - 81 * n + 720) / 2;
        }
        return (9 * n * n - 325 * n + 4440) / 2;
    }

    /** EXP qu'il faut pour passer de ce niveau au suivant. */
    static int pointsPourSuivant(int niveau) {
        if (niveau <= 15) {
            return 2 * niveau + 7;
        }
        if (niveau <= 30) {
            return 5 * niveau - 38;
        }
        return 9 * niveau - 158;
    }

    /** EXP totale d'un niveau et d'une barre remplie à « progression » (0 à 1). */
    static long total(int niveau, float progression) {
        float barre = Math.max(0f, Math.min(1f, progression));
        return pointsDuNiveau(niveau) + Math.round(barre * pointsPourSuivant(niveau));
    }

    static long total(Player joueur) {
        return total(joueur.getLevel(), joueur.getExp());
    }

    /** Niveau atteint depuis 0 avec autant d'EXP. */
    static int niveauAtteint(long points) {
        int niveau = (int) Math.max(0, Math.sqrt(Math.max(0, points) / 4.5));
        while (niveau > 0 && pointsDuNiveau(niveau) > points) {
            niveau--;
        }
        while (pointsDuNiveau(niveau + 1) <= points) {
            niveau++;
        }
        return niveau;
    }

    /** Met l'EXP du joueur à ce total exact : niveau et barre recalculés, relus à l'identique par {@link #total}. */
    static void fixer(Player joueur, long total) {
        long points = Math.max(0, Math.min(Integer.MAX_VALUE, total));
        int niveau = niveauAtteint(points);
        long reste = points - pointsDuNiveau(niveau);
        joueur.setLevel(niveau);
        joueur.setExp((float) reste / pointsPourSuivant(niveau));
        joueur.setTotalExperience((int) points);
    }
}
