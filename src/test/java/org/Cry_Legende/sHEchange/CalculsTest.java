package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** EXP (formules vanilla), montants écrits par les joueurs, codes & des textes. */
class CalculsTest {

    @Test
    void expDesNiveauxConnus() {
        assertEquals(0, Experience.pointsDuNiveau(0));
        assertEquals(352, Experience.pointsDuNiveau(16));
        assertEquals(394, Experience.pointsDuNiveau(17));
        assertEquals(1395, Experience.pointsDuNiveau(30));
        assertEquals(1507, Experience.pointsDuNiveau(31));
        assertEquals(1628, Experience.pointsDuNiveau(32));
        assertEquals(30970, Experience.pointsDuNiveau(100));
    }

    /** Ce que fixer() écrit (niveau, barre) se relit exactement par total(), jusqu'aux très grands totaux. */
    @Test
    void expEcriteEtRelueAuPointPres() {
        long[] totaux = {0, 1, 6, 7, 351, 352, 353, 1627, 1628, 30969, 30970, 123_456, 9_999_999, Integer.MAX_VALUE};
        for (long t : totaux) {
            int niveau = Experience.niveauAtteint(t);
            assertTrue(Experience.pointsDuNiveau(niveau) <= t && Experience.pointsDuNiveau(niveau + 1) > t, "total " + t);
            float barre = (float) (t - Experience.pointsDuNiveau(niveau)) / Experience.pointsPourSuivant(niveau);
            assertEquals(t, Experience.total(niveau, barre), "total " + t);
        }
        for (long t = 0; t < 200_000; t += 7) {
            int niveau = Experience.niveauAtteint(t);
            float barre = (float) (t - Experience.pointsDuNiveau(niveau)) / Experience.pointsPourSuivant(niveau);
            assertEquals(t, Experience.total(niveau, barre), "total " + t);
        }
    }

    /** Un échange qui pousserait l'EXP d'un joueur au-delà de ce que le jeu garde est refusé ; un côté inchangé est laissé. */
    @Test
    void expAuDelaDeLaLimiteRefusee() {
        long gros = Experience.pointsDuNiveau(25_000);
        assertTrue(gros > Experience.MAX);
        long[] apres = Experience.apres(1_000, gros, 10, 0);
        assertEquals(990, apres[0]);
        assertEquals(gros + 10, apres[1]);
        assertFalse(Experience.depasse(1_000, apres[0]));
        assertTrue(Experience.depasse(gros, apres[1]), "le surplus serait perdu");
        // un joueur au-delà de la limite qui ne reçoit ni ne donne rien n'est pas touché
        long[] rien = Experience.apres(gros, 50, 0, 0);
        assertFalse(Experience.depasse(gros, rien[0]));
        assertFalse(Experience.depasse(Experience.MAX - 5, Experience.apres(Experience.MAX - 5, 10, 0, 5)[0]));
        assertTrue(Experience.depasse(Experience.MAX - 5, Experience.apres(Experience.MAX - 5, 10, 0, 6)[0]));
    }

    @Test
    void montantsEcritsParLesJoueurs() {
        assertEquals(0, new BigDecimal("50000").compareTo(Echange.lireMontant("50k", true)));
        assertEquals(0, new BigDecimal("1500000").compareTo(Echange.lireMontant("1,5M", true)));
        assertEquals(0, new BigDecimal("2500000").compareTo(Echange.lireMontant("2 500 000", true)));
        assertEquals(0, new BigDecimal("12.5").compareTo(Echange.lireMontant("12,5", true)));
        assertEquals(BigDecimal.ZERO, Echange.lireMontant("0", true));
        assertEquals(BigDecimal.ZERO, Echange.lireMontant("0", false));
        assertNull(Echange.lireMontant("-5", true));
        assertNull(Echange.lireMontant("abc", true));
        assertNull(Echange.lireMontant("6e6", true));
        assertEquals(0, new BigDecimal("1500").compareTo(Echange.lireMontant("1,5k", false)));
        assertNull(Echange.lireMontant("12,5", false), "l'EXP se donne en points entiers");
    }

    @Test
    void codesEtVersMiniMessage() {
        assertEquals("<reset><gray><bold>« <reset><green><bold>SH", Textes.depuisLegacy("&7&l« &a&lSH"));
        assertEquals("<reset><#5DADE2>x", Textes.depuisLegacy("&#5DADE2x"));
        assertEquals("<green>sans code</green> & rien", Textes.depuisLegacy("<green>sans code</green> & rien"));
        assertEquals("a {b} c", Textes.remplacer("a {x} c", "x", "{b}"));
    }

    /** Un format de date écrit en français ferait échouer /echange historique : il est remplacé et dit au chargement. */
    @Test
    void formatDeDate() {
        List<String> dits = new ArrayList<>();
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.setFilter(r -> {
            dits.add(r.getMessage());
            return false;
        });
        assertEquals("dd/MM/yyyy", Reglages.formatDate("dd/MM/yyyy", log));
        assertTrue(dits.isEmpty());
        assertEquals("dd/MM/yy HH:mm", Reglages.formatDate("jj/MM/aaaa", log));
        assertEquals(1, dits.size());
    }
}
