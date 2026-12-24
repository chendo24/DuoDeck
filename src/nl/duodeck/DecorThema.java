package nl.duodeck;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Where a game takes place, read from what its source writes about it. "Action" can be a dolphin in the sea or a
 * ninja on a roof; the words in the description and under the photos know which of the two.
 */
final class DecorThema {
    private DecorThema() {}

    /** Words that point to a page. After an exclamation mark they weigh double: those hardly mean anything else. */
    private static final String[][] WOORDEN = {
            {"ruimte", "!spaceship", "!spacecraft", "!starship", "!space", "!starfighter", "!asteroid", "!asteroids", "alien", "aliens",
                    "galaxy", "galactic", "planet", "planets", "laser", "orbit", "extraterrestrial", "interstellar", "bydo", "shmup",
                    "shoot em up", "power ups"},
            {"zee", "!ocean", "!oceans", "!underwater", "!pirate", "!pirates", "!dolphin", "!submarine", "!mermaid", "sea", "ship", "sailing",
                    "shark", "sharks", "coral", "beach", "fish", "atlantis"},
            {"spook", "!vampire", "!vampires", "!zombie", "!zombies", "!ghost", "!ghosts", "!haunted", "!horror", "!undead", "!dracula", "demon",
                    "demons", "mansion", "cemetery", "graveyard", "hell", "nightmare", "occult", "possess", "coffin", "blood"},
            {"leger", "!soldier", "!soldiers", "!terrorist", "!terrorists", "!military", "!commando", "!commandos", "!world war", "army",
                    "tank", "tanks", "special forces", "guerrilla", "nazi", "nazis", "troops", "sniper", "machine gun", "grenades", "weapons"},
            {"wolken", "!aircraft", "!helicopter", "!airplane", "!fighter jet", "!air force", "!dogfight", "pilot", "plane", "planes", "jet",
                    "jets", "sky", "clouds", "missiles", "runway"},
            {"kasteel", "!castle", "!kingdom", "!princess", "!knight", "!knights", "!medieval", "!wizard", "!sorcerer", "dragon", "dragons",
                    "sword", "magic", "magical", "king", "prince", "dungeon", "dungeons", "spells", "elves", "crystal", "throne"},
            {"jungle", "!jungle", "!rainforest", "!dinosaur", "!dinosaurs", "!amazon", "!gorilla", "temple", "temples", "tribe", "ape", "monkey",
                    "ruins", "bananas", "vines"},
            {"woestijn", "!desert", "!cowboy", "!cowboys", "!wild west", "!pyramid", "!pyramids", "!egypt", "!egyptian", "!sultan", "sand",
                    "persia", "persian", "arabian", "outlaw", "outlaws", "pharaoh", "sheriff"},
            {"bloesem", "!ninja", "!ninjas", "!samurai", "!shinobi", "!shogun", "!kunoichi", "!feudal japan", "!edo", "katana", "shuriken", "geisha",
                    "tokyo", "dojo", "high school"},
            {"toekomst", "!robot", "!robots", "!cyborg", "!cyborgs", "!futuristic", "!mecha", "!cyberpunk", "!mechs", "android", "androids",
                    "future", "cyber", "computer", "mutant", "mutants", "laboratory", "scientist", "genetic", "colony", "technology"},
            {"stad", "!gang", "!gangs", "!gangster", "!police", "!mafia", "!crime", "!superhero", "!new york", "city", "streets", "street",
                    "detective", "cop", "cops", "criminal", "criminals", "murder", "drug", "villains"},
            {"arena", "!one on one", "!fighting game", "!martial arts", "!fighting tournament", "tournament", "fighters", "fighter", "opponent",
                    "opponents", "combos", "special moves", "knock out"},
            {"slagveld", "!gladiator", "!barbarian", "!amazon warrior", "!greek", "!spartan", "!viking", "!vikings", "!hordes", "warriors", "warrior",
                    "gods", "mythology", "axe", "roman", "empire"},
            {"heuvels", "!platformer", "!platform game", "!mushroom", "!hedgehog", "platform", "platforms", "platforming", "jump", "jumping",
                    "coins", "rings", "cute", "worlds"},
            {"sneeuw", "!snow", "!arctic", "!antarctica", "!snowman", "ice", "winter", "frozen", "mountain"},
            {"kermis", "!party game", "!minigames", "!mini games", "!microgames", "!circus", "!carnival", "!clown", "toys", "toy"},
            {"museum", "!courtroom", "!attorney", "!lawyer", "!museum", "trial", "court", "witness", "evidence", "art", "treasures"},
            {"boerderij", "!farm", "!crops", "!livestock", "village", "neighbors", "animals", "harvest", "town", "pets"},
            {"klas", "!classroom", "!lessons", "!teacher", "school", "learn", "exercises", "students", "brain"},
            {"overleven", "!survival", "!stranded", "!shipwrecked", "survive", "survivors", "wilderness", "shelter", "disaster"},
            {"doolhof", "!maze", "!mazes", "!labyrinth"},
            {"avontuur", "!expedition", "!treasure hunter", "!archaeologist", "treasure", "explore", "journey", "island", "adventurer"}};
    /** How sure a genre is of its own page before anybody has read a word. */
    private static int zeker(String genre) {
        switch (genre) {
            case "kasteel": case "heuvels": case "leger": case "slagveld": case "overleven": case "toekomst": return 2;
            case "stad": case "bloesem": return 3;
            case "avontuur": case "modelbaan": case "speelhal": return 1;
            default: return 0;
        }
    }
    private static final Pattern ACCENTEN = Pattern.compile("\\p{M}+"), REST = Pattern.compile("[^a-z0-9]+");
    static String schoon(String tekst) {
        String los = java.text.Normalizer.normalize(tekst.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD);
        return " " + REST.matcher(ACCENTEN.matcher(los).replaceAll("")).replaceAll(" ").trim() + " ";
    }
    /** The words above, once made ready to search for: between spaces, and which of them weigh double. */
    private static final String[][] ZOEK = new String[WOORDEN.length][];
    private static final boolean[][] ZWAAR = new boolean[WOORDEN.length][];
    static {
        for (int r = 0; r < WOORDEN.length; r++) {
            String[] rij = WOORDEN[r];
            ZOEK[r] = new String[rij.length];
            ZWAAR[r] = new boolean[rij.length];
            for (int i = 1; i < rij.length; i++) {
                ZWAAR[r][i] = rij[i].charAt(0) == '!';
                ZOEK[r][i] = " " + (ZWAAR[r][i] ? rij[i].substring(1) : rij[i]) + " ";
            }
        }
    }
    /** The page that fits these words best, or nothing when they do not say enough. */
    static String kies(String genre, String tekst) {
        if (tekst.isEmpty())
            return "";
        String t = schoon(tekst), beste = "";
        int hoogst = Math.max(1, zeker(genre));
        for (int r = 0; r < WOORDEN.length; r++) {
            String[] rij = WOORDEN[r];
            int punten = rij[0].equals(genre) ? zeker(genre) : 0;
            for (int i = 1; i < rij.length; i++)
                if (t.contains(ZOEK[r][i]))
                    punten += ZWAAR[r][i] ? 2 : 1;
            if (punten > hoogst) {
                hoogst = punten;
                beste = rij[0];
            }
        }
        return beste;
    }
}
