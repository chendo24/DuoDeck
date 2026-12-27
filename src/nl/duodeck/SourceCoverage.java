package nl.duodeck;

import java.util.*;

/** Precomputed support, not a promise of availability. The coverage depends only on the active
 * source set and the registered consoles, never on a partial shelf or its current search. */
final class SourceCoverage {
    private final Set<String> enabled;
    private final List<String> systems;
    private final Map<String, List<String>> active = new HashMap<>();
    private final Set<String> supported = new HashSet<>();

    SourceCoverage(Set<String> enabled) {
        this.enabled = new HashSet<>(enabled);
        systems = Systems.all;
        for (String code : systems)
            for (RomSources.Spec spec : RomSources.SPECS)
                if (RomSources.supported(spec.type, code)) {
                    supported.add(code);
                    if (enabled.contains(spec.type))
                        active.computeIfAbsent(code, k -> new ArrayList<>()).add(spec.name);
                }
    }

    boolean matches(Set<String> types) {
        return systems == Systems.all && enabled.equals(types);
    }

    boolean active(String code) {
        return active.containsKey(code);
    }

    String count(String code) {
        List<String> names = active.get(code);
        if (names != null)
            return names.size() == 1 ? "1 bron" : names.size() + " bronnen";
        if (supported.contains(code))
            return "Bronnen uit";
        return Guide.all.containsKey(code) ? "Titellijst" : "Eigen bestanden";
    }

    String description(String code) {
        List<String> names = active.get(code);
        if (names == null)
            return supported.contains(code) ? "Zet een passende bron aan bij Downloads & bronnen."
                    : Guide.all.containsKey(code) ? "Alleen een titellijst en je eigen bestanden."
                    : "Voor eigen bestanden in je ROM-map.";
        return String.join(" · ", names);
    }
}
