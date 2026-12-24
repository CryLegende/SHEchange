package org.Cry_Legende.sHEchange;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.socle.DialogBlindness;
import org.Cry_Legende.socle.ViaSupport;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Saisie d'un montant : dialogue du jeu (champ de texte, Valider, Annuler ; Échap vaut Annuler), ou chat pour un
 * client trop ancien pour les dialogues. Une seule saisie attendue par joueur.
 * <p>
 * Un client peut envoyer n'importe quel clic personnalisé quand il veut : chaque dialogue reçoit un jeton aléatoire,
 * glissé dans la clé de ses boutons (<code>shechange:&lt;saisie&gt;/&lt;jeton&gt;/&lt;action&gt;</code>). Un clic n'est
 * pris en compte que si la saisie et le jeton sont ceux attendus, une seule fois ; tout le reste est ignoré. La
 * réponse est rendue sur le fil du joueur.
 */
final class Saisie implements Listener {

    static final String ESPACE = "shechange";
    static final String CHAMP = "montant";
    private static final String VALIDER = "valider";
    private static final String ANNULER = "annuler";
    private static final int LARGEUR = 300;
    private static final SecureRandom HASARD = new SecureRandom();

    /** Ce que le plugin fait de la réponse, sur le fil du joueur. texte null : annulé (bouton, Échap, « annuler »). */
    interface Reponse {
        void recue(Player joueur, String texte);
    }

    /** Contenu d'un dialogue, textes MiniMessage déjà remplis. erreur : null si aucune. */
    record Ecran(List<String> titre, List<String> corps, String erreur, String champ, String initial,
                 String valider, String annuler, String messageChat) {
    }

    record Attente(String sorte, String jeton, boolean chat, Reponse reponse) {
    }

    private final SHEchange plugin;
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();

    Saisie(SHEchange plugin) {
        this.plugin = plugin;
    }

    /** Dialogues permis par la config et client assez récent (sans ViaVersion, tous les clients ont la version du serveur). */
    boolean dialoguePossible(Player joueur) {
        if (!plugin.reglages().dialogues) {
            return false;
        }
        try {
            if (!plugin.getServer().getPluginManager().isPluginEnabled("ViaVersion")) {
                return true;
            }
            return ViaSupport.protocol(joueur) >= plugin.reglages().protocoleMin;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    boolean attend(Player joueur) {
        return attentes.containsKey(joueur.getUniqueId());
    }

    /** Demande un montant (dialogue, ou chat en secours). Remplace une saisie déjà attendue. Sur le fil du joueur. */
    void demander(Player joueur, String sorte, Ecran ecran, Reponse reponse) {
        UUID id = joueur.getUniqueId();
        if (dialoguePossible(joueur)) {
            Attente attente = new Attente(sorte, jeton(), false, reponse);
            try {
                Dialog dialogue = construire(sorte, attente.jeton(), ecran);
                attentes.put(id, attente);
                plugin.aveugle().show(joueur, dialogue);
                return;
            } catch (RuntimeException e) {
                attentes.remove(id, attente);
                plugin.getLogger().log(Level.WARNING, "Dialogue « " + sorte + " » impossible pour " + joueur.getName()
                        + ", saisie par le chat : " + e, e);
            }
        }
        attentes.put(id, new Attente(sorte, jeton(), true, reponse));
        if (ecran.erreur() != null && !ecran.erreur().isEmpty()) {
            joueur.sendMessage(plugin.textes().lire(ecran.erreur()));
        }
        joueur.sendMessage(plugin.textes().lire(ecran.messageChat()));
    }

    /** Abandonne la saisie attendue de ce joueur et ferme son dialogue s'il en a un. Sur le fil du joueur. */
    void oublier(Player joueur) {
        Attente a = attentes.remove(joueur.getUniqueId());
        if (a != null && !a.chat()) {
            try {
                plugin.aveugle().close(joueur);
            } catch (RuntimeException ignore) {
                // client déjà parti
            }
        }
    }

    void vider() {
        attentes.clear();
    }

    private static String jeton() {
        byte[] b = new byte[16];
        HASARD.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    private Dialog construire(String sorte, String jeton, Ecran ecran) {
        Textes t = plugin.textes();
        List<DialogBody> corps = new ArrayList<>();
        for (String l : ecran.titre()) {
            corps.add(DialogBody.plainMessage(t.lire(l), LARGEUR));
        }
        if (ecran.erreur() != null && !ecran.erreur().isEmpty()) {
            corps.add(DialogBody.plainMessage(t.lire(ecran.erreur()), LARGEUR));
        }
        for (String l : ecran.corps()) {
            corps.add(DialogBody.plainMessage(t.lire(l), LARGEUR));
        }
        var champ = DialogInput.text(CHAMP, t.lire(ecran.champ())).width(LARGEUR).maxLength(32);
        if (ecran.initial() != null && !ecran.initial().isEmpty() && ecran.initial().length() <= 32) {
            champ.initial(ecran.initial());
        }
        // titre vide : l'icône d'avertissement du client reste seule sur sa ligne, le titre est en tête du corps
        DialogBase base = DialogBlindness.stayOpen(DialogBase.builder(Component.empty()))
                .canCloseWithEscape(true)
                .body(corps)
                .inputs(List.of(champ.build()))
                .build();
        ActionButton oui = ActionButton.builder(t.lire(ecran.valider()))
                .action(DialogAction.customClick(cle(sorte, jeton, VALIDER), null)).build();
        ActionButton non = ActionButton.builder(t.lire(ecran.annuler()))
                .action(DialogAction.customClick(cle(sorte, jeton, ANNULER), null)).build();
        return Dialog.create(f -> f.empty().base(base).type(DialogType.confirmation(oui, non)));
    }

    static Key cle(String sorte, String jeton, String action) {
        return Key.key(ESPACE, sorte + "/" + jeton + "/" + action);
    }

    /** {saisie, jeton, action} d'une clé du plugin, ou null. */
    static String[] lireCle(Key cle) {
        if (!ESPACE.equals(cle.namespace())) {
            return null;
        }
        String[] p = cle.value().split("/", -1);
        if (p.length != 3 || p[0].isEmpty() || p[1].length() != 32) {
            return null;
        }
        return VALIDER.equals(p[2]) || ANNULER.equals(p[2]) ? p : null;
    }

    /** La saisie attendue si le clic lui correspond (une seule fois), sinon null. */
    Attente prendre(UUID joueur, String sorte, String jeton) {
        Attente a = attentes.get(joueur);
        if (a == null || a.chat() || !a.sorte().equals(sorte)
                || !MessageDigest.isEqual(a.jeton().getBytes(StandardCharsets.UTF_8), jeton.getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        return attentes.remove(joueur, a) ? a : null;
    }

    @EventHandler
    public void clic(PlayerCustomClickEvent e) {
        Key id = e.getIdentifier();
        if (!ESPACE.equals(id.namespace()) || !(e.getCommonConnection() instanceof PlayerGameConnection connexion)) {
            return;
        }
        String[] p = lireCle(id);
        Player joueur = connexion.getPlayer();
        if (p == null) {
            return;
        }
        String texte = null;
        try {
            DialogResponseView vue = e.getDialogResponseView();
            texte = vue == null ? null : vue.getText(CHAMP);
        } catch (RuntimeException ignore) {
            // réponse illisible : champ vide
        }
        Attente a = prendre(joueur.getUniqueId(), p[0], p[1]);
        if (a == null) {
            return;
        }
        boolean valide = VALIDER.equals(p[2]);
        String reponse = valide ? (texte == null ? "" : texte) : null;
        if (!valide) {
            // Annuler ou Échap : le dialogue se ferme et la vue revient tout de suite
            plugin.surFilDe(joueur, () -> plugin.aveugle().close(joueur));
        }
        rendre(joueur, a, reponse);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncChatEvent e) {
        Player joueur = e.getPlayer();
        Attente a = attentes.get(joueur.getUniqueId());
        if (a == null || !a.chat()) {
            return;
        }
        e.setCancelled(true);
        if (!attentes.remove(joueur.getUniqueId(), a)) {
            return;
        }
        String texte = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        boolean annule = texte.equalsIgnoreCase(plugin.textes().brut("saisie.mot-annuler"));
        rendre(joueur, a, annule ? null : texte);
    }

    @EventHandler
    public void depart(PlayerQuitEvent e) {
        attentes.remove(e.getPlayer().getUniqueId());
    }

    private void rendre(Player joueur, Attente a, String texte) {
        plugin.surFilDe(joueur, () -> {
            try {
                a.reponse().recue(joueur, texte);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Saisie « " + a.sorte() + " » de " + joueur.getName() + " : " + ex, ex);
            }
        });
    }
}
