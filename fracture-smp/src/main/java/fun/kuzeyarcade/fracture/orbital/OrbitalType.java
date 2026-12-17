package fun.kuzeyarcade.fracture.orbital;

/** Every cannon in the Orbitals menu. */
public enum OrbitalType {
    ORBITAL("Orbital Cannon", "Stab shot drills straight down, Nuke shot rains rings of TNT."),
    RADAR("Radar Cannon", "Pick a formation: Even, Rings, Double rings, Original or Flower."),
    MOB("Mob Cannon", "Drops a squad of mobs from the sky onto the target."),
    VOID_PEARL("Void Pearl Cannon", "A wave of Void Stalkers hunts one player down."),
    PEARL_360("360 Pearl Cannon", "Fires pearls in a full circle and throws you to the target."),
    PORTAL("Portal Barrage", "Floating Nether portals open in the sky and drop TNT minecarts."),
    STASIS("Portal Stasis", "Hook a player and step out of a portal right in front of them.");

    public final String title, desc;
    OrbitalType(String title, String desc) { this.title = title; this.desc = desc; }

    public static OrbitalType parse(String s) {
        for (OrbitalType t : values()) if (t.name().equalsIgnoreCase(s)) return t;
        return null;
    }
}
