package org.Cry_Legende.sHEchange;

import org.Cry_Legende.sHEchange.Clics.Geste;
import org.Cry_Legende.sHEchange.Clics.Zone;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Le menu ne laisse passer au jeu que les clics qui restent dans l'inventaire du joueur. */
class ClicsTest {

    private static final Set<Geste> RIEN = EnumSet.of(Geste.REFUSER, Geste.IGNORER);

    @Test
    void lesCasesDeLAutreEtLeDecorNeBougentJamais() {
        for (Zone z : new Zone[]{Zone.SES_CASES, Zone.DECOR}) {
            for (InventoryAction a : InventoryAction.values()) {
                for (ClickType c : ClickType.values()) {
                    for (boolean d : new boolean[]{false, true}) {
                        assertTrue(RIEN.contains(Clics.decider(z, a, c, d)), z + " " + a + " " + c);
                    }
                }
            }
        }
    }

    @Test
    void leJeuNeToucheJamaisLeHautDuMenu() {
        for (Zone z : new Zone[]{Zone.MES_CASES, Zone.SES_CASES, Zone.BOUTON, Zone.DECOR}) {
            for (InventoryAction a : InventoryAction.values()) {
                for (ClickType c : ClickType.values()) {
                    for (boolean d : new boolean[]{false, true}) {
                        assertNotEquals(Geste.LAISSER, Clics.decider(z, a, c, d), z + " " + a + " " + c);
                    }
                }
            }
        }
    }

    @Test
    void pendantLeCompteAReboursAucunObjetNeBouge() {
        for (InventoryAction a : InventoryAction.values()) {
            for (ClickType c : ClickType.values()) {
                assertTrue(RIEN.contains(Clics.decider(Zone.MES_CASES, a, c, true)), a + " " + c);
                Geste g = Clics.decider(Zone.INVENTAIRE, a, c, true);
                assertNotEquals(Geste.AJOUTER, g, a + " " + c);
            }
        }
    }

    @Test
    void doubleClicToucheNumeriqueMilieuEtMainSecondaireRefuses() {
        for (Zone z : Zone.values()) {
            assertEquals(Geste.REFUSER, Clics.decider(z, InventoryAction.COLLECT_TO_CURSOR, ClickType.DOUBLE_CLICK, false), z.name());
            assertEquals(Geste.REFUSER, Clics.decider(z, InventoryAction.CLONE_STACK, ClickType.MIDDLE, false), z.name());
        }
        assertEquals(Geste.REFUSER, Clics.decider(Zone.MES_CASES, InventoryAction.HOTBAR_SWAP, ClickType.NUMBER_KEY, false));
        assertEquals(Geste.REFUSER, Clics.decider(Zone.MES_CASES, InventoryAction.HOTBAR_SWAP, ClickType.SWAP_OFFHAND, false));
        assertEquals(Geste.REFUSER, Clics.decider(Zone.MES_CASES, InventoryAction.DROP_ALL_SLOT, ClickType.CONTROL_DROP, false));
        assertEquals(Geste.REFUSER, Clics.decider(Zone.BOUTON, InventoryAction.HOTBAR_SWAP, ClickType.NUMBER_KEY, false));
        assertEquals(Geste.REFUSER, Clics.decider(Zone.BOUTON, InventoryAction.HOTBAR_SWAP, ClickType.SWAP_OFFHAND, false));
    }

    @Test
    void sacsRefusesDansLeMenu() {
        for (InventoryAction a : InventoryAction.values()) {
            if (a.name().contains("BUNDLE")) {
                assertEquals(Geste.REFUSER, Clics.decider(Zone.MES_CASES, a, ClickType.RIGHT, false), a.name());
            }
        }
    }

    @Test
    void gestesPermisSurSesPropresCases() {
        assertEquals(Geste.PRENDRE_TOUT, Clics.decider(Zone.MES_CASES, InventoryAction.PICKUP_ALL, ClickType.LEFT, false));
        assertEquals(Geste.PRENDRE_MOITIE, Clics.decider(Zone.MES_CASES, InventoryAction.PICKUP_HALF, ClickType.RIGHT, false));
        assertEquals(Geste.POSER_TOUT, Clics.decider(Zone.MES_CASES, InventoryAction.PLACE_ALL, ClickType.LEFT, false));
        assertEquals(Geste.POSER_UN, Clics.decider(Zone.MES_CASES, InventoryAction.PLACE_ONE, ClickType.RIGHT, false));
        assertEquals(Geste.ECHANGER_CURSEUR, Clics.decider(Zone.MES_CASES, InventoryAction.SWAP_WITH_CURSOR, ClickType.LEFT, false));
        assertEquals(Geste.RETIRER, Clics.decider(Zone.MES_CASES, InventoryAction.MOVE_TO_OTHER_INVENTORY, ClickType.SHIFT_LEFT, false));
    }

    @Test
    void majClicDepuisLInventaireVaDansSesCasesPasChezLAutre() {
        assertEquals(Geste.AJOUTER, Clics.decider(Zone.INVENTAIRE, InventoryAction.MOVE_TO_OTHER_INVENTORY, ClickType.SHIFT_LEFT, false));
        assertEquals(Geste.REFUSER, Clics.decider(Zone.INVENTAIRE, InventoryAction.MOVE_TO_OTHER_INVENTORY, ClickType.SHIFT_LEFT, true));
        assertEquals(Geste.LAISSER, Clics.decider(Zone.INVENTAIRE, InventoryAction.PICKUP_ALL, ClickType.LEFT, false));
        assertEquals(Geste.LAISSER, Clics.decider(Zone.INVENTAIRE, InventoryAction.HOTBAR_SWAP, ClickType.NUMBER_KEY, true));
    }

    @Test
    void boutons() {
        assertEquals(Geste.BOUTON, Clics.decider(Zone.BOUTON, InventoryAction.PICKUP_ALL, ClickType.LEFT, false));
        assertEquals(Geste.BOUTON, Clics.decider(Zone.BOUTON, InventoryAction.PICKUP_ALL, ClickType.LEFT, true));
        assertEquals(Geste.BOUTON, Clics.decider(Zone.BOUTON, InventoryAction.PLACE_ALL, ClickType.RIGHT, false));
    }
}
