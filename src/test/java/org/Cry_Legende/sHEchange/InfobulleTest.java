package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** L'infobulle d'un objet dans le rapport de fin et dans /shechange show : le jeu refuse une quantité hors de 1 à 99. */
class InfobulleTest {

    @Test
    void unePileOrdinaireGardeSaQuantite() {
        assertEquals(1, Echange.quantiteInfobulle(1));
        assertEquals(64, Echange.quantiteInfobulle(64));
        assertEquals(99, Echange.quantiteInfobulle(99));
    }

    /** Les piles pareilles réunies d'un échange fait (219 et 384 en prod) restent dans ce que le jeu accepte. */
    @Test
    void desPilesReuniesNeDepassentPas() {
        assertEquals(Echange.INFOBULLE_MAX, Echange.quantiteInfobulle(100));
        assertEquals(Echange.INFOBULLE_MAX, Echange.quantiteInfobulle(219));
        assertEquals(Echange.INFOBULLE_MAX, Echange.quantiteInfobulle(384));
        assertEquals(Echange.INFOBULLE_MAX, Echange.quantiteInfobulle(17 * 64));
        assertEquals(Echange.INFOBULLE_MAX, Echange.quantiteInfobulle(Integer.MAX_VALUE));
    }

    @Test
    void jamaisMoinsDeUn() {
        assertEquals(1, Echange.quantiteInfobulle(0));
        assertEquals(1, Echange.quantiteInfobulle(-5));
    }
}
