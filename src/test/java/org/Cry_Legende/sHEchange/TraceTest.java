package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** La ligne de trace d'un échange fait (commande « journal », SHLogs par défaut). */
class TraceTest {

    private static final String MODELE = "shlogs SHEchange echanges {joueur1} -> échange avec {joueur2} "
            + "({joueur1} a donné {donne1} ; {joueur2} a donné {donne2})";

    @Test
    void ceQueChacunADonne() {
        assertEquals("1 500 SHCoins, 100 EXP, 20x DIRT", Trace.donne("1 500 SHCoins", "100 EXP", "20x DIRT", "rien"));
        assertEquals("7x STONE", Trace.donne(null, null, "7x STONE", "rien"));
        assertEquals("2 500 000 SHCoins", Trace.donne("2 500 000 SHCoins", null, " ", "rien"));
        assertEquals("rien", Trace.donne(null, null, null, "rien"));
    }

    @Test
    void commandePrete() {
        assertEquals("shlogs SHEchange echanges Alice -> échange avec Bruno (Alice a donné 1 500 SHCoins ; Bruno a donné 7x STONE)",
                Trace.commande(MODELE, "joueur1", "Alice", "joueur2", "Bruno", "donne1", "1 500 SHCoins", "donne2", "7x STONE"));
        assertEquals("", Trace.commande(""));
        assertEquals("", Trace.commande(null));
        assertEquals("shlogs a b c", Trace.commande("/shlogs a b c"));
    }

    @Test
    void unNomDObjetNeCoupeNiNAjouteRien() {
        String c = Trace.commande(MODELE, "joueur1", "Alice", "joueur2", "Bruno",
                "donne1", "1x PAPER (ligne\nop Alice\r§4rouge)", "donne2", "rien");
        assertFalse(c.contains("\n") || c.contains("\r") || c.contains("§"), c);
        assertTrue(c.startsWith("shlogs SHEchange echanges Alice"));
        String long_ = Trace.commande(MODELE, "joueur1", "A", "joueur2", "B", "donne1", "x".repeat(10_000), "donne2", "rien");
        assertEquals(Trace.LONGUEUR_MAX, long_.length());
    }
}
