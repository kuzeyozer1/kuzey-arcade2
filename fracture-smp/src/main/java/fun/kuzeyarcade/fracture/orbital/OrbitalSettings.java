package fun.kuzeyarcade.fracture.orbital;

/** One player's chosen settings for every cannon (changed in the Orbitals menu or with /orbital set). */
public class OrbitalSettings {
    public String selected = "ORBITAL";
    /** ORBITAL cannon: STAB or NUKE. */
    public String shot = "NUKE";
    public int stabDepth = 24;
    public int nukeRings = 5;
    public String radarPattern = "RINGS";
    public int radarRadius = 16;
    public String mob = "zombie";
    public int mobCount = 6;
    public boolean expanded = false;
    public int portals = 4;
    public boolean portalBlockDamage = true;
    public boolean breakPortals = true;
    public boolean stasisGuards = true;
    public int guardCount = 3;

    public OrbitalSettings copy() {
        OrbitalSettings s = new OrbitalSettings();
        s.selected = selected; s.shot = shot; s.stabDepth = stabDepth; s.nukeRings = nukeRings;
        s.radarPattern = radarPattern; s.radarRadius = radarRadius; s.mob = mob; s.mobCount = mobCount;
        s.expanded = expanded; s.portals = portals; s.portalBlockDamage = portalBlockDamage;
        s.breakPortals = breakPortals; s.stasisGuards = stasisGuards; s.guardCount = guardCount;
        return s;
    }

    /** Set one setting by name (used by the menu and /orbital set). Returns an error text or null. */
    public String set(String key, String value) {
        try {
            switch (key.toLowerCase()) {
                case "selected" -> { if (OrbitalType.parse(value) == null) return "Unknown cannon"; selected = value.toUpperCase(); }
                case "shot" -> { if (!value.equalsIgnoreCase("stab") && !value.equalsIgnoreCase("nuke")) return "Use stab or nuke"; shot = value.toUpperCase(); }
                case "stabdepth" -> stabDepth = clamp(value, 4, 64);
                case "nukerings" -> nukeRings = clamp(value, 1, 10);
                case "pattern" -> { if (RadarPattern.parse(value) == null) return "Patterns: even, rings, double_rings, original, flower"; radarPattern = value.toUpperCase(); }
                case "radius" -> radarRadius = clamp(value, 4, 40);
                case "mob" -> { if (!OrbitalManager.MOBS.containsKey(value.toLowerCase())) return "Mobs: " + String.join(", ", OrbitalManager.MOBS.keySet()); mob = value.toLowerCase(); }
                case "mobcount" -> mobCount = clamp(value, 1, 20);
                case "expanded" -> expanded = Boolean.parseBoolean(value);
                case "portals" -> portals = clamp(value, 1, 8);
                case "portaldamage" -> portalBlockDamage = Boolean.parseBoolean(value);
                case "breakportals" -> breakPortals = Boolean.parseBoolean(value);
                case "guards" -> stasisGuards = Boolean.parseBoolean(value);
                case "guardcount" -> guardCount = clamp(value, 1, 6);
                default -> { return "Unknown setting " + key; }
            }
        } catch (NumberFormatException e) {
            return "That needs a number";
        }
        return null;
    }

    private static int clamp(String v, int lo, int hi) { return Math.max(lo, Math.min(hi, Integer.parseInt(v))); }
}
