package org.Cry_Legende.sHEchange;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Les objets d'un échange noté en texte (journal repris, liste de /echange historique). */
class ObjetNoteTest {

    @Test
    void objetsSimples() {
        assertEquals(List.of(new ObjetNote(20, "DIRT", null), new ObjetNote(384, "OAK_LOG", null)),
                ObjetNote.lire("20x DIRT, 384x OAK_LOG"));
        assertEquals(List.of(), ObjetNote.lire(null));
        assertEquals(List.of(), ObjetNote.lire(""));
    }

    /** Un nom donné par un joueur contient ce qu'il veut : il ne coupe pas la liste. */
    @Test
    void nomsAvecVirgulesEtParentheses() {
        assertEquals(List.of(new ObjetNote(1, "BOOK", "Main Dorée III"), new ObjetNote(2, "STONE", null)),
                ObjetNote.lire("1x BOOK (Main Dorée III), 2x STONE"));
        assertEquals(List.of(new ObjetNote(1, "DIAMOND_SWORD", "Lame, vraiment (très) belle"), new ObjetNote(3, "DIRT", null)),
                ObjetNote.lire("1x DIAMOND_SWORD (Lame, vraiment (très) belle), 3x DIRT"));
        assertEquals(List.of(new ObjetNote(5, "PAPER", "Bon (100)")), ObjetNote.lire("5x PAPER (Bon (100))"));
    }
}
